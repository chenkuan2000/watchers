package com.chenkuan.watchers.copy.mirror;

import com.chenkuan.watchers.CacheMirror;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.copy.SyncModeSpec;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 缓存镜像：持有新旧实例，提供同步所需的原子操作（拷贝、双写、等待、替换），
 * 以及 REALTIME 系列的临时缓冲（写、删都登记，回放时按停留时间计算剩余 TTL）。
 * 流程编排交给模式对应的同步模板，本类不做任何模式分支判断。
 * <p>
 * 通用缓冲逻辑与缓存实现无关，放在抽象层；
 * Caffeine / Guava 的拷贝与原语操作由各版本模块的子类提供。
 * 本类只依赖 {@link MirrorContext}，不依赖任务编排层的具体类型。
 * <p>
 * 业务写行为完全由 {@link CacheSyncMode} 推导，不再维护显式阶段状态：
 * <ul>
 *   <li>需要双写但不保留 TTL（FULL / INCREMENTAL）：业务写直接落新实例；</li>
 *   <li>需要双写且保留 TTL（REALTIME / REALTIME_CONSISTENT，即
 *       {@code isNeedDualWrite() && isPreserveTtl()}）：启用临时缓冲。
 *       首次回放前（回放次数为 0，拷贝期）业务写只登记缓冲；
 *       首次回放后（回放次数 &gt; 0，窗口期）业务写同时落新实例与临时缓冲。</li>
 * </ul>
 * 缓冲内部的复合操作（登记 / 清空 / 排干）用缓冲自身的内部锁保证一致，
 * 这不是代理的业务写锁，临界区只有内存 Map 操作，不包裹缓存读写。
 *
 * @author chenkuan
 */
public abstract class AbstractCacheMirror implements CacheMirror<Object, Object> {

    protected final MirrorContext cacheCamp;

    /**
     * 临时缓冲已回放的次数：仅 REALTIME 系列使用。
     * 0 表示拷贝期（业务写只登记缓冲），&gt; 0 表示已完成交接、进入三重写期。
     * <p>
     * 用 {@link AtomicInteger} 而非 {@code volatile int}：{@code ++} / {@code --}
     * 是读-改-写复合操作，volatile 无法保证原子性（Sonar 也会报 Non-atomic operation
     * on volatile field）；所有变更必须通过 {@code incrementAndGet()} / {@code set()} 完成。
     */
    private final AtomicInteger replayCount = new AtomicInteger();

    /**
     * 临时缓冲的内部锁：只保护缓冲 Map 的复合操作，不包裹缓存读写
     */
    private final Object bufferLock = new Object();

    /**
     * 临时缓冲：key -> 最近一次写入（value 为 null 表示删除标记）。
     * 复合操作在 bufferLock 内进行
     */
    private final Map<Object, BufferedWrite> buffer = new ConcurrentHashMap<>();

    /**
     * 缓冲期内发生过整体清空（invalidateAll）。回放时先对新实例执行清空，
     * 再应用清空之后登记的写入，避免清空前的旧值复活。bufferLock 内读写
     */
    private boolean pendingClear;

    protected AbstractCacheMirror(MirrorContext cacheCamp) {
        this.cacheCamp = Objects.requireNonNull(cacheCamp, "cacheCamp");
    }

    public MirrorContext getCacheCamp() {
        return cacheCamp;
    }

    public CacheSyncMode getMode() {
        return cacheCamp.getMode();
    }

    /**
     * 开启双写：把旧实例的新写入直接同步到新实例
     */
    public void startDualWrite() {
        replayCount.set(0);
        cacheCamp.getOldProxy().startSync(this);
    }

    /**
     * 开启捕获：注册镜像并开始缓冲期，业务写（含删除）只登记临时缓冲，
     * 不直写新实例。REALTIME 系列拷贝期使用
     */
    public void startCapture() {
        replayCount.set(0);
        cacheCamp.getOldProxy().startSync(this);
    }

    /**
     * 摘除双写（带 owner 校验：只摘本镜像挂上的双写）。
     * 无论同步成败都要执行，避免旧代理一直往新实例写
     */
    public void stopDualWrite() {
        cacheCamp.getOldProxy().stopSync(this);
    }

    /**
     * 等待预热窗口。窗口为 0 时 sleep(0) 立即返回，流程保持连贯
     */
    public void awaitSyncWindow() {
        try {
            Thread.sleep(cacheCamp.getSyncWindow().toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("同步等待失败", e);
        }
    }

    /**
     * 持代理的切换写锁执行拷贝动作（REALTIME_CONSISTENT 使用）：
     * 与所有业务写互斥，消除拷贝与回放阶段的并发乱序。
     * 窗口等待不得放入此临界区
     */
    public void runExclusiveCopy(Runnable action) {
        cacheCamp.getOldProxy().runExclusive(action);
    }

    /**
     * 回放临时缓冲：原子排干（取快照并清空），按登记的写入时刻计算剩余 TTL 写入新实例；
     * 已过期的条目对新实例执行失效（而不是跳过，避免拷贝阶段带来的旧值残留）；
     * 删除标记回放为失效；缓冲期内的整体清空先回放为新实例清空。
     * <p>
     * 排干是原子的，但「应用快照」在缓冲锁外执行：应用期间的新写入仍会登记缓冲，
     * 由下一次回放或交接处理。应用与业务直写之间的顺序不保证（设计如此，见 README）
     */
    public void flushBuffer() {
        Map<Object, BufferedWrite> snapshot;
        boolean clear;
        synchronized (bufferLock) {
            if (buffer.isEmpty() && !pendingClear) {
                replayCount.incrementAndGet();
                return;
            }
            snapshot = new HashMap<>(buffer);
            buffer.clear();
            clear = pendingClear;
            pendingClear = false;
        }
        if (clear) {
            invalidateAllNew();
        }
        long baseline = bufferTtlBaselineMillis();
        long now = System.nanoTime();
        for (Map.Entry<Object, BufferedWrite> entry : snapshot.entrySet()) {
            BufferedWrite write = entry.getValue();
            if (write.value == null) {
                //删除标记：回放为失效，防止拷贝阶段的旧值复活
                invalidateNew(entry.getKey());
                continue;
            }
            if (baseline <= 0) {
                //TTL 不可知：按新实例自身策略写入
                putToNew(entry.getKey(), write.value);
                continue;
            }
            long remaining = baseline - (now - write.writeNanos) / 1_000_000L;
            if (remaining <= 0) {
                //缓冲中停留超过 TTL：只做一次判断，过期即失效（短 TTL 场景不适合本模式，设计如此）
                invalidateNew(entry.getKey());
            } else {
                putToNewWithTtl(entry.getKey(), write.value, remaining);
            }
        }
        replayCount.incrementAndGet();
    }

    /**
     * 交接为三重写的显式标记。三重写状态由 {@code replayCount.get() > 0} 派生：
     * 首次 flushBuffer 完成后业务写自动进入三重写，本方法不执行任何回放。
     * 首次回放由模板显式编排（copyEntries → flushBuffer → enableTripleWrite），
     * 若在此处再做一次 flush，真实镜像会比模板/探针多回放一次，破坏「两次回放」契约。
     */
    public void enableTripleWrite() {
        // 仅为显式语义保留：三重写由首次回放后的 replayCount 自动生效，这里不再 flush
    }

    /**
     * 丢弃临时缓冲并回到初始状态（回放次数归零）。成功收尾与失败清理都要调用，
     * 避免缓冲长期持有业务 value 的强引用
     */
    public void discardBuffer() {
        synchronized (bufferLock) {
            buffer.clear();
            pendingClear = false;
        }
        replayCount.set(0);
    }

    /**
     * 替换缓存实例，后续读写落到新实例。只在同步全部成功后调用。
     * 具体的「摘双写 → 切实例 → 重建监控」由上下文的编排层实现保证原子性
     */
    public void replaceCache() {
        cacheCamp.replaceCache();
    }

    /**
     * 是否启用临时缓冲：需要双写且需要保留 TTL 的模式（REALTIME 系列）
     */
    private boolean buffered() {
        SyncModeSpec spec = SyncModeSpec.of(cacheCamp.getMode());
        return spec.isNeedDualWrite() && spec.isPreserveTtl();
    }

    @Override
    public void afterPut(Object key, Object value) {
        if (!buffered()) {
            putToNew(key, value);
            return;
        }
        if (replayCount.get() == 0) {
            record(key, value);
            return;
        }
        putToNew(key, value);
        record(key, value);
    }

    @Override
    public void afterPutAll(Map<? extends Object, ? extends Object> map) {
        for (Map.Entry<? extends Object, ? extends Object> entry : map.entrySet()) {
            afterPut(entry.getKey(), entry.getValue());
        }
    }

    @Override
    public void afterInvalidate(Object key) {
        if (!buffered()) {
            invalidateNew(key);
            return;
        }
        if (replayCount.get() == 0) {
            record(key, null);
            return;
        }
        invalidateNew(key);
        record(key, null);
    }

    @Override
    public void afterInvalidateAll(Iterable<?> keys) {
        for (Object key : keys) {
            afterInvalidate(key);
        }
    }

    @Override
    public void afterInvalidateAll() {
        if (!buffered()) {
            invalidateAllNew();
            return;
        }
        if (replayCount.get() == 0) {
            recordClear();
            return;
        }
        invalidateAllNew();
        recordClear();
    }

    /**
     * 登记一次写入/删除标记到临时缓冲
     */
    private void record(Object key, Object value) {
        synchronized (bufferLock) {
            buffer.put(key, new BufferedWrite(value, System.nanoTime()));
        }
    }

    /**
     * 登记一次整体清空到临时缓冲
     */
    private void recordClear() {
        synchronized (bufferLock) {
            buffer.clear();
            pendingClear = true;
        }
    }

    /**
     * 拷贝旧实例当前的存量数据到新实例。由同步模板调用，故为 public
     */
    public abstract void copyEntries();

    /**
     * 按指定剩余 TTL 写入新实例。无法按 key 设置 TTL 的实现（Caffeine 2.x / Guava）
     * 回退普通写入，按新实例完整 TTL 计时
     */
    protected abstract void putToNewWithTtl(Object key, Object value, long remainingMillis);

    /**
     * 临时缓冲回放的 TTL 基准（毫秒）：以旧缓存的写 TTL 为基准；
     * 旧缓存无写 TTL 时回退新缓存配置的 TTL；都不可知返回 -1（回放按新实例自身策略写入）
     */
    protected abstract long bufferTtlBaselineMillis();

    protected abstract void putToNew(Object key, Object value);

    protected abstract void putAllToNew(Map<? extends Object, ? extends Object> map);

    protected abstract void invalidateNew(Object key);

    protected abstract void invalidateAllNew(Iterable<?> keys);

    protected abstract void invalidateAllNew();

    /**
     * 缓冲中的一次写入：value 为 null 表示删除标记；writeNanos 用于计算停留时长
     */
    private static final class BufferedWrite {
        private final Object value;
        private final long writeNanos;

        private BufferedWrite(Object value, long writeNanos) {
            this.value = value;
            this.writeNanos = writeNanos;
        }
    }
}
