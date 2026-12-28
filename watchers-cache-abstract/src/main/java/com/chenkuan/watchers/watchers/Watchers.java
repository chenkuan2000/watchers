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

    /**
     * 条目内容 / key 遍历的硬上限：单次最多返回多少条。
     * <p>
     * 防止大缓存一次性构造全量快照导致内存暴涨与敏感信息过量暴露；
     * {@code readEntries(null)} 或超限的 limit 一律收敛到该值。
     */
    public static final int MAX_ENTRIES_SIZE = 10_000;

    /**
     * 把调用方传入的 limit 收敛到合法范围：{@code null} / 非正 / 超过硬上限都按硬上限处理。
     * 该收敛属于行为契约变更：此前 {@code null} 表示不限制（全量拉取）。
     */
    public static int normalizeLimit(Integer limit) {
        if (limit == null || limit <= 0 || limit > MAX_ENTRIES_SIZE) {
            return MAX_ENTRIES_SIZE;
        }
        return limit;
    }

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
     * @param limit 最多返回多少条；{@code null} 或非正数按默认硬上限
     *              {@value #MAX_ENTRIES_SIZE} 处理（不再表示不限制）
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
