package com.chenkuan.watchers;

/**
 * 缓存热替换同步模式。
 * <p>
 * 每个模式自带行为参数（是否双写、是否拷贝存量），并对应一个同步模板实现，
 * 由实现层的模板工厂按模式分发执行。
 *
 * @author chenkuan
 */
public enum CacheSyncMode {

    /**
     * 不同步：只替换缓存实例，不拷贝旧数据、不双写。
     * 新缓存从空开始，适用于可以接受冷启动的场景。
     * INCREMENTAL 的预热窗口为 0 时会退化为本模式。
     */
    NONE(false, false, null),

    /**
     * 快照模式，把旧的数据同步到新缓存实例。不双写，不看预热窗口
     */
    SNAPSHOT(false, true, null),

    /**
     * 增量模式：只在预热期，将数据写入新缓存。
     * 预热窗口（syncWindow）为 0 时没有并行期，退化为 {@link #NONE}
     */
    INCREMENTAL(true, false, NONE),

    /**
     * 全量：快照模式+增量模式。历史的和增量的都要。
     * 预热窗口（syncWindow）为 0 时没有并行期，退化为 {@link #SNAPSHOT}
     */
    FULL(true, true, SNAPSHOT),

    /**
     * 实时：全量+驱逐模式。同时会驱逐过期的缓存
     * 不再维护，不推荐使用，废弃
     */
    @Deprecated
    REALTIME(true, true, SNAPSHOT),

    /**
     * 实时-严格：保持新老数据完全一致
     * 不再维护，不推荐使用，废弃
     */
    @Deprecated
    REALTIME_CONSISTENT(true, true, SNAPSHOT);

    /**
     * 是否双写：预热窗口内把旧实例的新写入同步到新实例
     */
    private final boolean needDualWrite;

    /**
     * 是否拷贝存量：把旧实例当前的数据拷贝到新实例
     */
    private final boolean needCopySnapshot;

    /**
     * 预热窗口为 0（无并行期）时退化成的模式；{@code null} 表示自身已是最简形态，不再退化
     */
    private final CacheSyncMode zeroWindowFallback;

    CacheSyncMode(boolean needDualWrite, boolean needCopySnapshot, CacheSyncMode zeroWindowFallback) {
        this.needDualWrite = needDualWrite;
        this.needCopySnapshot = needCopySnapshot;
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
     * 按预热窗口解析实际生效的模式。
     * <p>
     * 窗口为 0 时不存在双缓存并行期，依赖增量的模式退化为固定模式：
     * {@link #INCREMENTAL} → {@link #NONE}，{@link #FULL} → {@link #SNAPSHOT}。
     * 退化目标本身不双写，因此只需退化一次。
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
