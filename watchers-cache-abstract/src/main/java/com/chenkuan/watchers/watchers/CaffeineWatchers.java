package com.chenkuan.watchers.watchers;


import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheEntrySnapshot;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Policy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;

/**
 * Caffeine 缓存的监控视图。
 * <p>
 * 持有的 {@code caffeineCache} 是 watchers 代理实例，因此热替换后读到的始终是当前生效的缓存，
 * 不会读到被替换掉的旧实例。
 *
 * @author chenkuan
 */

public class CaffeineWatchers extends Watchers {

    private final String name;
    private final Cache<?, ?> caffeineCache;
    private final CacheConfig cacheConfig;

    public CaffeineWatchers(String name, Cache<?, ?> caffeineCache, CacheConfig cacheConfig) {
        this.name = name;
        this.caffeineCache = caffeineCache;
        this.cacheConfig = cacheConfig;
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public Long getSize() {
        return (caffeineCache.estimatedSize());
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
     * 遍历读取条目，并尽量给出剩余过期时间。
     * <p>
     * 两个实现细节：
     * <ol>
     *   <li>用 {@code asMap()} 而不是 {@code getIfPresent}：后者会累加命中/未命中统计，
     *       遍历一次就把统计打乱，页面上的命中率会失真。</li>
     *   <li>固定 {@code expireAfterWrite}（或 {@code expireAfterAccess}）的缓存
     *       {@code policy().expireVariably()} 为空，只能用「配置的 TTL - ageOf(key)」反推剩余时间；
     *       两者都拿不到时返回 {@code null}，即 TTL 不可知，而不是假装 0。</li>
     * </ol>
     */
    @Override
    @SuppressWarnings("unchecked")
    public List<CacheEntrySnapshot> readEntries(Integer limit) {
        Map<Object, Object> asMap = ((Cache<Object, Object>) caffeineCache).asMap();
        Policy<Object, Object> policy = ((Cache<Object, Object>) caffeineCache).policy();

        Optional<Policy.Expiration<Object, Object>> writeFixed = policy.expireAfterWrite();
        Optional<Policy.Expiration<Object, Object>> accessFixed = policy.expireAfterAccess();
        Optional<Policy.VarExpiration<Object, Object>> variable = policy.expireVariably();

        //同时配置写过期与访问过期时，剩余存活时间取两者中较短者（与 Caffeine 实际生效语义一致）
        long writeTtlMillis = writeFixed
                .map(expiration -> expiration.getExpiresAfter(TimeUnit.MILLISECONDS))
                .orElse(-1L);
        long accessTtlMillis = accessFixed
                .map(expiration -> expiration.getExpiresAfter(TimeUnit.MILLISECONDS))
                .orElse(-1L);
        long configuredTtlMillis;
        if (writeTtlMillis > 0 && accessTtlMillis > 0) {
            configuredTtlMillis = Math.min(writeTtlMillis, accessTtlMillis);
        } else if (writeTtlMillis > 0) {
            configuredTtlMillis = writeTtlMillis;
        } else {
            configuredTtlMillis = accessTtlMillis;
        }

        int cap = normalizeLimit(limit);
        List<CacheEntrySnapshot> entries = new ArrayList<>();

        for (Object key : asMap.keySet()) {
            if (entries.size() >= cap) {
                break;
            }
            Object value = asMap.get(key);
            // 遍历与读取之间可能刚好到期被淘汰
            if (value == null) {
                continue;
            }
            entries.add(new CacheEntrySnapshot(key, value,
                    remainingTtl(policy, writeFixed, accessFixed, variable,
                            key, writeTtlMillis, accessTtlMillis),
                    configuredTtlMillis));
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
        for (Object key : caffeineCache.asMap().keySet()) {
            if (keys.size() >= MAX_ENTRIES_SIZE) {
                break;
            }
            keys.add(key);
        }
        return java.util.Collections.unmodifiableSet(keys);
    }

    private Long remainingTtl(Policy<Object, Object> policy,
                              Optional<Policy.Expiration<Object, Object>> writeFixed,
                              Optional<Policy.Expiration<Object, Object>> accessFixed,
                              Optional<Policy.VarExpiration<Object, Object>> variable,
                              Object key,
                              long writeTtlMillis,
                              long accessTtlMillis) {
        //同时配置两种固定过期时，剩余时间取两者中较小值（任一方先到期即过期）
        Long writeRemaining = fixedRemaining(writeFixed, key, writeTtlMillis);
        Long accessRemaining = fixedRemaining(accessFixed, key, accessTtlMillis);
        if (writeRemaining != null && accessRemaining != null) {
            return Math.max(0L, Math.min(writeRemaining, accessRemaining));
        }
        if (writeRemaining != null) {
            return writeRemaining;
        }
        if (accessRemaining != null) {
            return accessRemaining;
        }
        if (variable.isPresent()) {
            OptionalLong left = variable.get().getExpiresAfter(key, TimeUnit.MILLISECONDS);
            return left.isPresent() ? Math.max(0L, left.getAsLong()) : null;
        }
        return null;
    }

    private Long fixedRemaining(Optional<Policy.Expiration<Object, Object>> fixed,
                                Object key,
                                long ttlMillis) {
        if (!fixed.isPresent() || ttlMillis <= 0) {
            return null;
        }
        OptionalLong age = fixed.get().ageOf(key, TimeUnit.MILLISECONDS);
        return age.isPresent() ? Math.max(0L, ttlMillis - age.getAsLong()) : null;
    }
}
