package com.chenkuan.watchers;

/**
 * @author chenkuan
 */
public class CacheStatsSnapshot {

    private final long hitCount;
    private final long missCount;
    private final long loadSuccessCount;
    private final long loadFailureCount;
    private final long totalLoadTime;
    private final long evictionCount;
    private final double hitRate;
    private final double missRate;
    private final long requestCount;

    public CacheStatsSnapshot(long hitCount,
                              long missCount,
                              long loadSuccessCount,
                              long loadFailureCount,
                              long totalLoadTime,
                              long evictionCount,
                              double hitRate,
                              double missRate,
                              long requestCount) {
        this.hitCount = hitCount;
        this.missCount = missCount;
        this.loadSuccessCount = loadSuccessCount;
        this.loadFailureCount = loadFailureCount;
        this.totalLoadTime = totalLoadTime;
        this.evictionCount = evictionCount;
        this.hitRate = hitRate;
        this.missRate = missRate;
        this.requestCount = requestCount;
    }

    public long getHitCount() {
        return hitCount;
    }

    public long getMissCount() {
        return missCount;
    }

    public long getLoadSuccessCount() {
        return loadSuccessCount;
    }

    public long getLoadFailureCount() {
        return loadFailureCount;
    }

    public long getTotalLoadTime() {
        return totalLoadTime;
    }

    public long getEvictionCount() {
        return evictionCount;
    }

    public double getHitRate() {
        return hitRate;
    }

    public double getMissRate() {
        return missRate;
    }

    public long getRequestCount() {
        return requestCount;
    }
}
