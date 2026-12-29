package com.chenkuan.watchers;

import com.chenkuan.watchers.api.WatchersDashboardClient;

/**
 * 缓存中一条数据的只读快照。
 * <p>
 * 用途是让使用方通过 {@link WatchersDashboardClient#listEntries(String)} 观察缓存内容，
 * 而不需要直接操作底层缓存实例 —— 后者会让使用方与具体缓存实现（Caffeine / Guava）耦合。
 * <p>
 * <b>关于过期时间</b>：{@code remainingTtlMillis} 依赖 Caffeine 的
 * {@code policy().ageOf()} 反推，跨实现没有统一语义。因此它是
 * <b>Caffeine 专属能力</b>，Guava 等实现返回 {@code null}，使用方必须容忍空值。
 *
 * @author chenkuan
 */
public class CacheEntrySnapshot {

    private final Object key;

    private final Object value;

    /**
     * 剩余存活毫秒数。
     * <p>
     * {@code null} 有两种含义：缓存未配置过期策略，或当前实现对 TTL 不可知（如 Guava）。
     */
    private final Long remainingTtlMillis;

    /**
     * 缓存配置的固定过期时间（毫秒）。
     * <p>
     * 未配置或不可知时为 {@code -1}，仅用于页面展示配置值，不参与剩余时间计算。
     */
    private final long ttlMillis;

    public CacheEntrySnapshot(Object key, Object value, Long remainingTtlMillis, long ttlMillis) {
        this.key = key;
        this.value = value;
        this.remainingTtlMillis = remainingTtlMillis;
        this.ttlMillis = ttlMillis;
    }

    public Object getKey() {
        return key;
    }

    public Object getValue() {
        return value;
    }

    /**
     * @return 剩余存活毫秒数；不可知时为 {@code null}
     */
    public Long getRemainingTtlMillis() {
        return remainingTtlMillis;
    }

    /**
     * @return 配置的固定过期毫秒数；未配置或不可知时为 {@code -1}
     */
    public long getTtlMillis() {
        return ttlMillis;
    }
}
