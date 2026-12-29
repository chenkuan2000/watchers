package com.chenkuan.watchers.copy;

import com.chenkuan.watchers.CacheSyncMode;

import java.util.Objects;

/**
 * 同步模式的执行参数（内部语义）：把 {@link CacheSyncMode} 对应的双写、拷贝存量、
 * 等待窗口、保留 TTL、独占拷贝与零窗口退化规则收拢在实现层，对外契约枚举只保留模式常量。
 * <p>
 * 参数是同步行为的单一事实来源，镜像与同步模板统一通过这里读取；
 * 枚举与模板实现是否一致仍由 {@code SyncTemplateFactory} 在静态初始化时用探针镜像校验。
 *
 * @author chenkuan
 */
public final class SyncModeSpec {

    private final CacheSyncMode mode;

    /**
     * 是否需要把业务写同步到新实例（REALTIME 系列表现为「捕获」）
     */
    private final boolean needDualWrite;

    /**
     * 是否需要把旧实例的存量数据拷贝到新实例
     */
    private final boolean needCopySnapshot;

    /**
     * 是否存在需要等待的预热窗口（窗口时长由调用方传入，这里只表达「要不要等」）
     */
    private final boolean needAwaitWindow;

    /**
     * 拷贝存量时是否保留剩余 TTL（仅 Caffeine 3.x 具备按 key 设置 TTL 的能力）
     */
    private final boolean preserveTtl;

    /**
     * 拷贝存量时是否持有代理的切换写锁（与业务写互斥，消除交接阶段乱序）
     */
    private final boolean exclusiveCopy;

    private SyncModeSpec(CacheSyncMode mode,
                         boolean needDualWrite,
                         boolean needCopySnapshot,
                         boolean needAwaitWindow,
                         boolean preserveTtl,
                         boolean exclusiveCopy) {
        this.mode = mode;
        this.needDualWrite = needDualWrite;
        this.needCopySnapshot = needCopySnapshot;
        this.needAwaitWindow = needAwaitWindow;
        this.preserveTtl = preserveTtl;
        this.exclusiveCopy = exclusiveCopy;
    }

    /**
     * 取模式对应的执行参数
     */
    public static SyncModeSpec of(CacheSyncMode mode) {
        Objects.requireNonNull(mode, "sync mode must not be null");
        switch (mode) {
            case NONE:
                // 只换实例，不双写、不拷贝、不等窗口
                return new SyncModeSpec(mode, false, false, false, false, false);
            case SNAPSHOT:
                // 只搬当前存量，无并行期；拷贝时尽量迁移剩余 TTL
                return new SyncModeSpec(mode, false, true, false, true, false);
            case INCREMENTAL:
                // 只靠窗口期双写补增量，不搬存量
                return new SyncModeSpec(mode, true, false, true, false, false);
            case FULL:
                // 双写 + 搬存量，两者都做；拷贝重置写入时间（TTL 续期），故不保留剩余 TTL
                return new SyncModeSpec(mode, true, true, true, false, false);
            case REALTIME:
                // 临时缓冲保证拷贝期一致，全程不加锁
                return new SyncModeSpec(mode, true, true, true, true, false);
            case REALTIME_CONSISTENT:
                // 交接阶段持切换写锁，消除并发乱序
                return new SyncModeSpec(mode, true, true, true, true, true);
            default:
                throw new IllegalStateException("unsupported sync mode: " + mode);
        }
    }

    /**
     * 该参数属于哪个模式
     */
    public CacheSyncMode getMode() {
        return mode;
    }

    public boolean isNeedDualWrite() {
        return needDualWrite;
    }

    public boolean isNeedCopySnapshot() {
        return needCopySnapshot;
    }

    public boolean isNeedAwaitWindow() {
        return needAwaitWindow;
    }

    public boolean isPreserveTtl() {
        return preserveTtl;
    }

    public boolean isExclusiveCopy() {
        return exclusiveCopy;
    }

    /**
     * 按预热窗口解析当前模式实际生效的模式。
     * <p>
     * 窗口为 0 时只有 {@link CacheSyncMode#FULL} 退化为 {@link CacheSyncMode#SNAPSHOT}；
     * 其余模式不退化，按同一流程执行（INCREMENTAL 开双写后立即收尾，
     * REALTIME 系列靠临时缓冲保证拷贝期一致）。
     *
     * @param hasSyncWindow 是否存在有效的预热窗口
     * @return 实际生效的模式
     */
    public CacheSyncMode resolve(boolean hasSyncWindow) {
        return resolve(mode, hasSyncWindow);
    }

    /**
     * 按预热窗口解析指定模式实际生效的模式（静态便捷入口）
     */
    public static CacheSyncMode resolve(CacheSyncMode mode, boolean hasSyncWindow) {
        Objects.requireNonNull(mode, "sync mode must not be null");
        if (!hasSyncWindow && mode == CacheSyncMode.FULL) {
            // 没有窗口就没有增量可补，等价于只搬一次快照
            return CacheSyncMode.SNAPSHOT;
        }
        return mode;
    }
}
