package com.chenkuan.watchers;

/**
 * 缓存热替换同步模式。
 * <p>
 * 每个模式自带行为参数（是否双写、是否拷贝存量、是否等窗口、是否保留 TTL、是否拷贝期加锁），
 * 并对应一个同步模板实现，由实现层的模板工厂按模式分发执行。
 * 枚举参数是行为的单一事实来源，模板工厂在静态初始化时校验两者一致。
 *
 * @author chenkuan
 */
public enum CacheSyncMode {

    /**
     * none，什么都不做，直接切换到新话暖场
     */
    NONE(false, false, false, false, false, null),

    /**
     * 快照模式：旧缓存条目拷贝到新缓存，无双写窗口期
     * 1、拷贝（Caffeine3.x会同时迁移ttl）
     * 2、切换
     */
    SNAPSHOT(false, true, false, true, false, null),

    /**
     * 增量模式：窗口期双写，不拷贝旧缓存条目
     * 1、开启双写
     * 2、切换
     */
    INCREMENTAL(true, false, true, false, false, null),

    /**
     * 全量模式：快照 + 增量，开启双写，并把旧缓存条目拷贝到新缓存（如果新的已经写入，旧的不会覆盖）
     * 1、开启双写
     * 2、拷贝
     * 3、切换
     */
    FULL(true, true, true, false, false, SNAPSHOT),

    /**
     * 实时：临时缓冲 + 两次回放，拷贝与双写期间数据保持一致，全程不加锁。
     * <ol>
     *   <li>开启捕获：业务写落旧缓存的同时登记进临时缓冲（写、删都登记）；</li>
     *   <li>拷贝旧缓存存量到新实例（Caffeine 3.x 迁移剩余 TTL）；</li>
     *   <li>第一次回放：按缓冲中记录的写入时刻计算剩余 TTL 写入新实例，
     *       已过期的条目对新实例执行失效（而不是跳过，避免拷贝带来的旧值残留）；</li>
     *   <li>清空缓冲，切换为三重写（旧缓存 + 新缓存 + 缓冲）；</li>
     *   <li>预热窗口内持续双写；</li>
     *   <li>第二次回放：把窗口期缓冲增量补进新实例（同样按时间算 TTL、过期即失效）；</li>
     *   <li>收尾切换实例。</li>
     * </ol>
     * 剩余 TTL 以旧缓存为基准；旧缓存无写 TTL 时回退新缓存配置的 TTL。
     * Caffeine 2.x 与 Guava 不迁移 TTL，一律按新缓存完整 TTL 计时。
     * <p>
     * <b>设计如此的并发限制（不加锁，不可避免，详见 README）</b>：
     * 回放与清空缓冲、回放与三重写之间不是原子的，存在丢写/旧值覆盖新值的窗口；
     * 同一 key 的并发写入镜像回调顺序不保证，可能以旧值覆盖新值。
     * 临时缓冲中停留超过 TTL 的条目只做一次判断（过期即失效），短 TTL 场景不适合本模式。
     * <p>
     * 不做零窗口退化：窗口为 0 时仍走完整流程，拷贝期靠临时缓冲保证一致。
     */
    REALTIME(true, true, true, true, false, null),

    /**
     * 实时-关键交接阶段一致（<b>命名沿袭，非端到端强一致</b>）：在 {@link #REALTIME} 基础上，
     * 仅「拷贝存量 + 首次回放 + 三重写交接」阶段持有代理的切换写锁，与业务写互斥，
     * 消除该阶段的并发乱序；预热窗口等待与收尾回放<b>不持锁</b>，仍允许 REALTIME 的全部限制。
     * <p>
     * <b>契约（保证 / 不保证）</b>：
     * <ul>
     *   <li>保证：交接阶段无并发乱序（业务写与拷贝/首刷/交接互斥）；最终一致；
     *       失败时旧缓存继续服务（摘双写、丢弃新实例与缓冲），不存在半切换状态；</li>
     *   <li>不保证：窗口期同 key 写入顺序；收尾回放与业务直写之间的顺序；
     *       短 TTL 条目在缓冲内的存活精度（缓冲中停留超过 TTL 只判断一次，过期即失效）。</li>
     * </ul>
     * <p>
     * 不做额外的过期驱逐：靠 TTL 对齐让新旧实例自然同步过期
     * （Caffeine 3.x 拷贝时按 key 迁移剩余 TTL；2.x 与 Guava 不迁移，按新缓存 TTL 计时）。
     */
    REALTIME_CONSISTENT(true, true, true, true, true, null);

    /**
     * 是否双写：把旧实例的新写入同步到新实例（REALTIME 系列在拷贝期先写临时缓冲）
     */
    private final boolean needDualWrite;

    /**
     * 是否拷贝存量：把旧实例当前的数据拷贝到新实例
     */
    private final boolean needCopySnapshot;

    /**
     * 是否等待预热窗口（窗口内保持双写）
     */
    private final boolean needAwaitWindow;

    /**
     * 拷贝时是否保留旧实例的剩余 TTL（不因拷贝重置写入时间而续期）。
     * 仅 Caffeine 3.x 能真正落地；2.x 与 Guava 按新缓存完整 TTL 计时
     */
    private final boolean preserveTtl;

    /**
     * 拷贝与首次回放阶段是否持有切换写锁（与业务写互斥）
     */
    private final boolean exclusiveCopy;

    /**
     * 预热窗口为 0（无并行期）时退化成的模式；{@code null} 表示不退化，按同一流程执行。
     * 当前仅 FULL → SNAPSHOT 保留退化
     */
    private final CacheSyncMode zeroWindowFallback;

    CacheSyncMode(boolean needDualWrite,
                  boolean needCopySnapshot,
                  boolean needAwaitWindow,
                  boolean preserveTtl,
                  boolean exclusiveCopy,
                  CacheSyncMode zeroWindowFallback) {
        this.needDualWrite = needDualWrite;
        this.needCopySnapshot = needCopySnapshot;
        this.needAwaitWindow = needAwaitWindow;
        this.preserveTtl = preserveTtl;
        this.exclusiveCopy = exclusiveCopy;
        this.zeroWindowFallback = zeroWindowFallback;
    }

    /**
     * 是否需要把旧实例的新写入双写到新实例
     */
    public boolean isNeedDualWrite() {
        return needDualWrite;
    }

    /**
     * 是否需要拷贝旧实例当前的存量数据
     */
    public boolean isNeedCopySnapshot() {
        return needCopySnapshot;
    }

    /**
     * 是否需要等待预热窗口
     */
    public boolean isNeedAwaitWindow() {
        return needAwaitWindow;
    }

    /**
     * 拷贝时是否需要保留旧实例的剩余 TTL
     */
    public boolean isPreserveTtl() {
        return preserveTtl;
    }

    /**
     * 拷贝与首次回放阶段是否需要持有切换写锁
     */
    public boolean isExclusiveCopy() {
        return exclusiveCopy;
    }

    /**
     * 按预热窗口解析实际生效的模式。
     * <p>
     * 窗口为 0 时只有 {@link #FULL} 退化为 {@link #SNAPSHOT}；
     * 其余模式不退化，按同一流程执行（INCREMENTAL 开双写后立即收尾，
     * REALTIME 系列靠临时缓冲保证拷贝期一致）。
     *
     * @param hasSyncWindow 是否存在有效的预热窗口
     * @return 实际生效的模式
     */
    public CacheSyncMode resolve(boolean hasSyncWindow) {
        if (hasSyncWindow || zeroWindowFallback == null) {
            return this;
        }
        return zeroWindowFallback;
    }
}
