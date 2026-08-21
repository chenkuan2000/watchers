package com.chenkuan.watchers.cache.client;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.watchers.Watchers;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Watchers 对外 API 入口：查询监控信息、热替换缓存、清理与注销。
 *
 * @author chenkuan
 */

public class WatchersManager {

    private final WatchersRegistrar watchersRegistrar;

    public WatchersManager(WatchersRegistrar watchersRegistrar) {
        this.watchersRegistrar = watchersRegistrar;
    }

    /**
     * 获取单个缓存的配置（监控面板）
     */
    public CacheConfig getDashboard(String cacheName) {
        return getConfig(cacheName);
    }

    /**
     * 获取全部缓存配置（监控面板）
     */
    public List<CacheConfig> getDashboard() {
        return listConfigs();
    }

    /**
     * 获取单个缓存配置
     */
    public CacheConfig getConfig(String cacheName) {
        return requireWatchers(cacheName).getConfig();
    }

    /**
     * 获取全部缓存配置
     */
    public List<CacheConfig> listConfigs() {
        return getWatchers().values().stream()
                .map(Watchers::getConfig)
                .collect(Collectors.toList());
    }

    /**
     * 获取单个缓存当前条目数
     */
    public Long getSize(String cacheName) {
        return requireWatchers(cacheName).getSize();
    }

    /**
     * 获取全部缓存当前条目数，key 为缓存名
     */
    public Map<String, Long> getSizes() {
        Map<String, Long> sizes = new LinkedHashMap<>();
        for (Map.Entry<String, Watchers> entry : getWatchers().entrySet()) {
            sizes.put(entry.getKey(), entry.getValue().getSize());
        }
        return Collections.unmodifiableMap(sizes);
    }

    /**
     * 列出全部已监控缓存名
     */
    public Set<String> listCacheNames() {
        return Collections.unmodifiableSet(getWatchers().keySet());
    }

    /**
     * 已监控缓存数量
     */
    public int count() {
        return getWatchers().size();
    }

    /**
     * 获取全部 CacheWatchers（只读视图）
     */
    public Map<String, Watchers> getWatchers() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(watchersRegistrar.getWatchers()));
    }

    /**
     * 获取指定 CacheWatchers
     */
    public Watchers getWatchers(String cacheName) {
        return watchersRegistrar.getWatchers(cacheName);
    }

    /**
     * 按新配置热替换缓存实例
     */
    public void replaceCache(String cacheName, CacheConfig cacheConfig) {
        Objects.requireNonNull(cacheName, "cacheName must not be null");
        Objects.requireNonNull(cacheConfig, "cacheConfig must not be null");
        if (!existsWatchers(cacheName)) {
            throw new IllegalArgumentException("cache not watched: " + cacheName);
        }
        if (cacheConfig.getCacheName() == null || cacheConfig.getCacheName().isEmpty()) {
            cacheConfig.setCacheName(cacheName);
        }
        watchersRegistrar.replaceCache(cacheName, cacheConfig);
    }

    /**
     * 清空指定缓存中的全部条目（不卸载监控）
     */
    public void clearCache(String cacheName) {
        Objects.requireNonNull(cacheName, "cacheName must not be null");
        if (!existsWatchers(cacheName)) {
            throw new IllegalArgumentException("cache not watched: " + cacheName);
        }
        watchersRegistrar.clearCache(cacheName);
    }

    /**
     * 清空全部已监控缓存中的条目（不卸载监控）
     */
    public void clearAll() {
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.clearCache(cacheName);
        }
    }

    /**
     * 移除指定缓存的监控（不销毁 Spring Bean）
     */
    public void removeWatchers(String cacheName) {
        Objects.requireNonNull(cacheName, "cacheName must not be null");
        watchersRegistrar.removeWatchers(cacheName);
    }

    /**
     * 判断 CacheWatchers 是否存在
     */
    public boolean existsWatchers(String cacheName) {
        return watchersRegistrar.existsWatchers(cacheName);
    }

    private Watchers requireWatchers(String cacheName) {
        Objects.requireNonNull(cacheName, "cacheName must not be null");
        Watchers watchers = getWatchers(cacheName);
        if (watchers == null) {
            throw new IllegalArgumentException("cache not watched: " + cacheName);
        }
        return watchers;
    }

}
