package com.chenkuan.watchers.cache.config;

/**
 * watchers 的配置项。
 *
 * @author chenkuan
 */
public final class WatchersProperties {

    /**
     * 全局总开关，配置键为 {@code watchers.enable}。
     */
    public static final String ENABLE_KEY = "watchers.enable";

    /**
     * 客户端分项开关的注解缺省值内部属性，由 {@code @EnableCacheWatchers} 写入；
     * 使用方可提供 {@code WatchersConfig} Bean 覆盖，不应直接配置这些键。
     */
    public static final String CACHE_ENABLE_KEY = "watchers.internal.cache.enabled";

    public static final String DASHBOARD_ENABLE_KEY = "watchers.internal.dashboard.enabled";

    public static final String ITSELF_ENABLE_KEY = "watchers.internal.itself.enabled";

    private WatchersProperties() {
    }
}
