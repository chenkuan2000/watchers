package com.chenkuan.watchers.copy.task;

import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.CacheSyncMode;

import java.time.Duration;

/**
 * 缓存集中营：同步相关参数与运行时实例统一存放，便于管理与回溯。
 *
 * @author kuan
 */
public class CacheCamp {

    private final String cacheName;
    private final CacheConfig newConfig;
    private final CacheSyncMode mode;
    private final Duration syncWindow;
    private final WatchersRegistrar watchersRegistrar;

    private AbstractCacheProxy oldProxy;
    private Object oldCache;
    private Object newCache;

    public CacheCamp(String cacheName,
                     CacheConfig newConfig,
                     CacheSyncMode mode,
                     Duration syncWindow,
                     WatchersRegistrar watchersRegistrar) {
        this.cacheName = cacheName;
        this.newConfig = newConfig;
        this.mode = mode;
        this.syncWindow = syncWindow;
        this.watchersRegistrar = watchersRegistrar;
    }

    //懒创建，将所有缓存实例的操作放到同步之前，保证数据没有被中间过程篡改
    public void init() {
        this.oldProxy = watchersRegistrar.getCacheProxy(cacheName);
        this.newCache = watchersRegistrar.createCacheInstance(cacheName, newConfig);
        this.oldCache = oldProxy.getExample();
    }

    public String getCacheName() {
        return cacheName;
    }

    public CacheConfig getNewConfig() {
        return newConfig;
    }

    public CacheSyncMode getMode() {
        return mode;
    }

    public Duration getSyncWindow() {
        return syncWindow;
    }

    public WatchersRegistrar getWatchersRegistrar() {
        return watchersRegistrar;
    }

    public AbstractCacheProxy getOldProxy() {
        return oldProxy;
    }

    public Object getOldCache() {
        return oldCache;
    }

    public Object getNewCache() {
        return newCache;
    }
}
