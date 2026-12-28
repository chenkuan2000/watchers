package com.chenkuan.watchers.factory;


import com.chenkuan.watchers.watchers.Watchers;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Watchers 注册表：每个 {@code WatchersRegistrar} 实例各自持有一份，
 * 不再使用静态全局 Map，避免同一 JVM 多 Spring Context 互相污染。
 *
 * @author chenkuan
 */
public class WatchersFactory {

    private final Map<String, Watchers> cacheWatchersMap = new ConcurrentHashMap<>();

    public void registerCacheWatchers(String cacheName, Watchers watchers) {
        cacheWatchersMap.put(cacheName, watchers);
    }

    public Watchers getCacheWatchers(String cacheName) {
        return cacheWatchersMap.get(cacheName);
    }

    public Map<String, Watchers> getCacheWatchers() {
        return Collections.unmodifiableMap(cacheWatchersMap);
    }

    public void removeCacheWatchers(String cacheName) {
        cacheWatchersMap.remove(cacheName);
    }

    /**
     * 清空注册表（容器关闭时复位）
     */
    public void clear() {
        cacheWatchersMap.clear();
    }

}
