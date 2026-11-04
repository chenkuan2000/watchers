package com.chenkuan.watchers.copy;

/**
 * 缓存热替换同步模式。
 *
 * @author chenkuan
 */
public enum CacheSyncMode {

    /**
     * 快照模式，把旧的数据同步到新缓存实例
     */
    SNAPSHOT,

    /**
     * 增量模式：只在预热期，将数据写入新缓存
     */
    INCREMENTAL,

    /**
     * 全量：快照模式+增量模式。历史的和增量的都要
     */
    FULL,

    /**
     * 实时：全量+驱逐模式。同时会驱逐过期的缓存
     * 不再维护，不推荐使用，废弃
     */
    @Deprecated
    REALTIME,

    /**
     * 实时-严格：保持新老数据完全一致
     * 不再维护，不推荐使用，废弃
     */
    @Deprecated
    REALTIME_CONSISTENT
}
