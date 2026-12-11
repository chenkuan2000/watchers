package com.chenkuan.watchers.cache.starter;

/**
 * 各缓存框架的版本判别标记。
 * @author chenkuan
 */
public final class CacheVersionMarker {

    /**
     * Caffeine 都有
     */
    public static final String CAFFEINE = "com.github.benmanes.caffeine.cache.Caffeine";

    /**
     * Caffeine 3.x 独有
     */
    public static final String CAFFEINE3 = "com.github.benmanes.caffeine.cache.Policy$FixedRefresh";

    /**
     * Caffeine 2.x 独有
     */
    public static final String CAFFEINE2 = "com.github.benmanes.caffeine.base.UnsafeAccess";

    /**
     * Guava 都有
     */
    public static final String GUAVA = "com.google.common.cache.CacheBuilder";

    /**
     * Guava 23.x有，21.x没有
     */
    public static final String GUAVA23 = "com.google.common.util.concurrent.FluentFuture";

    private CacheVersionMarker() {
    }
}
