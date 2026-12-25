package com.chenkuan.watchers.watchers;


import com.chenkuan.watchers.CacheConfig;

/**
 * 缓存的监控视图：承载「这个被纳管的缓存长什么样」的只读查询能力。
 * <p>
 * 实现类负责把各自缓存实现（Caffeine / Guava）的差异收敛到统一语义，
 * 上层 {@code WatchersClient} 只面向本类，不需要知道底层是哪种缓存。
 *
 * @author chenkuan
 */

public abstract class Watchers {

    public abstract String getName();

    public abstract Long getSize();

    public abstract CacheConfig getConfig();

    /**
     * 条目内容是否可读。
     * <p>
     * 默认 {@code false}：新增实现若未覆写 {@link #readEntries}，上层会退化为空列表，
     * 而不是抛异常 —— 读内容属于增强能力，不应该让监控整体不可用。
     */
    public boolean isEntriesReadable() {
        return false;
    }

    /**
     * 读取条目内容。
     * <p>
     * 调用方必须先确认 {@link #isEntriesReadable()} 为 {@code true}。
     * 实现约定：
     * <ul>
     *   <li>只读遍历，不得写入或改变任何条目；</li>
     *   <li>不得触发命中/未命中统计累加；</li>
     *   <li>并发下允许读到不一致的瞬时状态，但不能抛异常。</li>
     * </ul>
     *
     * @param limit 最多返回多少条；{@code null} 或非正数表示不限制
     * @return 条目快照；默认不可读，返回空列表
     */
    public java.util.List<com.chenkuan.watchers.CacheEntrySnapshot> readEntries(Integer limit) {
        return java.util.Collections.emptyList();
    }

    /**
     * 读取当前全部 key（瞬时快照）。
     * <p>
     * 实现约定与 {@link #readEntries} 一致：只读遍历、不累加统计、并发下不抛异常。
     * 默认不可读，返回空集合；可读的实现（{@link #isEntriesReadable()} 为 {@code true}）应覆写。
     */
    public java.util.Set<Object> readKeys() {
        return java.util.Collections.emptySet();
    }
}
