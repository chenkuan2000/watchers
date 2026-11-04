package com.chenkuan.watchers;

/**
 * @author chenkuan
 */
public class CacheSnapshot {

    private final String cacheName;

    private final String cacheKind;

    private final Long size;

    private final CacheConfig config;

    private final CacheStatsSnapshot stats;

    public CacheSnapshot(String cacheName, String cacheKind, Long size, CacheConfig config, CacheStatsSnapshot stats) {
        this.cacheName = cacheName;
        this.cacheKind = cacheKind;
        this.size = size;
        this.config = config;
        this.stats = stats;
    }

    public String getCacheName() {
        return cacheName;
    }

    public String getCacheKind() {
        return cacheKind;
    }

    public Long getSize() {
        return size;
    }

    public CacheConfig getConfig() {
        return config;
    }

    public CacheStatsSnapshot getStats() {
        return stats;
    }
}
