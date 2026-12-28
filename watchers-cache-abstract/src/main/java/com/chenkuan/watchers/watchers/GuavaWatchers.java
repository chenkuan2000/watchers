package com.chenkuan.watchers.watchers;


import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheEntrySnapshot;
import com.google.common.cache.Cache;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Guava 缓存的监控视图。
 * <p>
 * 持有的是 watchers 代理实例，热替换后读到的始终是当前缓存。
 * <p>
 * <b>TTL 限制</b>：Guava 没有提供按 key 查询剩余存活时间的公开 API，
 * 因此这里的 {@code remainingTtlMillis} 恒为 {@code null}，表示「TTL 不可知」。
 * 这是与 Caffeine 实现的已知差异，使用方必须容忍空值。
 *
 * @author chenkuan
 */

public class GuavaWatchers extends Watchers {

    private final String name;
    private final Cache<?, ?> guavaCache;
    private final CacheConfig cacheConfig;

    public GuavaWatchers(String name, Cache<?, ?> guavaCache, CacheConfig cacheConfig) {
        this.name = name;
        this.guavaCache = guavaCache;
        this.cacheConfig = cacheConfig;
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public Long getSize() {
        return guavaCache.size();
    }

    @Override
    public CacheConfig getConfig() {
        return cacheConfig;
    }

    @Override
    public boolean isEntriesReadable() {
        return true;
    }

    /**
     * 用 {@code asMap()} 只读遍历。
     * <p>
     * 不用 {@code getIfPresent}：那会累加命中/未命中统计，跨一遍列表就把命中率改写。
     */
    @Override
    @SuppressWarnings("unchecked")
    public List<CacheEntrySnapshot> readEntries(Integer limit) {
        Map<Object, Object> asMap = ((Cache<Object, Object>) guavaCache).asMap();

        int cap = normalizeLimit(limit);
        List<CacheEntrySnapshot> entries = new ArrayList<>();

        for (Object key : asMap.keySet()) {
            if (entries.size() >= cap) {
                break;
            }
            Object value = asMap.get(key);
            if (value == null) {
                continue;
            }
            // Guava 无法按 key 反推剩余存活时间，如实返回不可知
            entries.add(new CacheEntrySnapshot(key, value, null, -1L));
        }
        return entries;
    }

    /**
     * 只读遍历 key。用 {@code asMap().keySet()} 的拷贝，不累加命中/未命中统计，
     * 也避免调用方拿到活视图后误改缓存。
     * 条数超过硬上限 {@value #MAX_ENTRIES_SIZE} 时截断，防止大缓存触发全量拷贝膨胀。
     */
    @Override
    public java.util.Set<Object> readKeys() {
        java.util.Set<Object> keys = new java.util.LinkedHashSet<>();
        for (Object key : guavaCache.asMap().keySet()) {
            if (keys.size() >= MAX_ENTRIES_SIZE) {
                break;
            }
            keys.add(key);
        }
        return java.util.Collections.unmodifiableSet(keys);
    }
}
