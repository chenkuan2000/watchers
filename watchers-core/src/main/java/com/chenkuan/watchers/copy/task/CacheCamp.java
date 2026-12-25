package com.chenkuan.watchers.copy.task;

import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.CacheSyncMode;

import java.time.Duration;

/**
 * 缓存集中营：同步相关参数与运行时实例统一存放，便于管理与回溯。
 * <p>
 * 这里只存数据，不做任何动作：初始化、模式预处理、镜像创建统一由
 * {@link CacheCampUtils} 负责，避免数据载体自身夹带流程逻辑。
 *
 * @author kuan
 */
public class CacheCamp {

    private final String cacheName;
    private final CacheConfig newConfig;
    private final Duration syncWindow;
    private final WatchersRegistrar watchersRegistrar;

    /**
     * 实际生效的同步模式。提交时是调用方指定的模式，
     * 预处理阶段按预热窗口退化后回写，之后不再变化
     */
    private CacheSyncMode mode;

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

    public String getCacheName() {
        return cacheName;
    }

    public CacheConfig getNewConfig() {
        return newConfig;
    }

    public CacheSyncMode getMode() {
        return mode;
    }

    /**
     * 仅供 {@link CacheCampUtils} 在预处理阶段回写生效模式
     */
    void setMode(CacheSyncMode mode) {
        this.mode = mode;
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

    /**
     * 仅供 {@link CacheCampUtils} 在初始化阶段回填
     */
    void setOldProxy(AbstractCacheProxy oldProxy) {
        this.oldProxy = oldProxy;
    }

    public Object getOldCache() {
        return oldCache;
    }

    /**
     * 仅供 {@link CacheCampUtils} 在初始化阶段回填
     */
    void setOldCache(Object oldCache) {
        this.oldCache = oldCache;
    }

    public Object getNewCache() {
        return newCache;
    }

    /**
     * 仅供 {@link CacheCampUtils} 在初始化阶段回填
     */
    void setNewCache(Object newCache) {
        this.newCache = newCache;
    }
}
