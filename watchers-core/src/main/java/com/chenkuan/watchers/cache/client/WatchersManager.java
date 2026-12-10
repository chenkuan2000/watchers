package com.chenkuan.watchers.cache.client;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheSnapshot;
import com.chenkuan.watchers.CacheStatsSnapshot;
import com.chenkuan.watchers.copy.CacheSyncMode;
import com.chenkuan.watchers.copy.CacheSyncService;
import com.chenkuan.watchers.copy.task.SyncTask;
import com.chenkuan.watchers.copy.task.TaskManager;
import com.chenkuan.watchers.watchers.CaffeineWatchers;
import com.chenkuan.watchers.watchers.GuavaWatchers;
import com.chenkuan.watchers.watchers.Watchers;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;

import java.time.Duration;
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

    private static final Logger log = LoggerFactory.getLogger(WatchersManager.class);

    private final WatchersRegistrar watchersRegistrar;
    private final CacheSyncService cacheSyncService;

    public WatchersManager(WatchersRegistrar watchersRegistrar) {
        this(watchersRegistrar, new CacheSyncService(watchersRegistrar, new TaskManager()));
    }

    public WatchersManager(WatchersRegistrar watchersRegistrar, CacheSyncService cacheSyncService) {
        this.watchersRegistrar = watchersRegistrar;
        this.cacheSyncService = cacheSyncService;
    }

    /**
     * 获取单个缓存监控快照
     */
    public CacheSnapshot getDashboard(String cacheName) {
        return getSnapshot(cacheName);
    }

    /**
     * 获取全部缓存监控快照
     */
    public List<CacheSnapshot> getDashboard() {
        return listSnapshots();
    }

    /**
     * 获取单个缓存监控快照
     */
    public CacheSnapshot getSnapshot(String cacheName) {
        Watchers watchers = requireWatchers(cacheName);
        return toSnapshot(watchers);
    }

    /**
     * 获取全部缓存监控快照
     */
    public List<CacheSnapshot> listSnapshots() {
        return getWatchers().values().stream()
                .map(this::toSnapshot)
                .collect(Collectors.toList());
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
     * 获取单个缓存统计；未开启 recordStats 时可能为空快照或全 0
     */
    public CacheStatsSnapshot getStats(String cacheName) {
        requireWatchers(cacheName);
        return watchersRegistrar.getStats(cacheName);
    }

    /**
     * 获取全部缓存统计，key 为缓存名
     */
    public Map<String, CacheStatsSnapshot> getStats() {
        Map<String, CacheStatsSnapshot> stats = new LinkedHashMap<>();
        for (String cacheName : listCacheNames()) {
            stats.put(cacheName, watchersRegistrar.getStats(cacheName));
        }
        return Collections.unmodifiableMap(stats);
    }


    /**
     * 缓存实现类型：CAFFEINE / GUAVA / UNKNOWN
     */
    public String getCacheKind(String cacheName) {
        return resolveCacheKind(requireWatchers(cacheName));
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
        if (StringUtils.isEmpty(cacheName)){
            throw new IllegalArgumentException("cacheName不能为空!");
        }
        if (ObjectUtils.isEmpty(cacheConfig)){
            throw new IllegalArgumentException("cacheConfig不能为空!");
        }
        if (!existsWatchers(cacheName)) {
            throw new IllegalArgumentException("cacheName不存在! " + cacheName);
        }

        if (cacheConfig.getCacheName() == null || cacheConfig.getCacheName().isEmpty()) {
            cacheConfig.setCacheName(cacheName);
        }

        watchersRegistrar.replaceCache(cacheName, cacheConfig);
    }

    /**
     * 替换缓存
     */
    public SyncTask cacheReplace(String cacheName,
                                 CacheConfig newCacheConfig,
                                 CacheSyncMode mode,
                                 Duration syncWindow) {
        if (!existsWatchers(cacheName)) {
            throw new IllegalArgumentException("缓存不存在" + cacheName);
        }
        if (newCacheConfig.getCacheName() == null || newCacheConfig.getCacheName().isEmpty()) {
            newCacheConfig.setCacheName(cacheName);
        }
        return cacheSyncService.syncReplace(cacheName, newCacheConfig, mode, syncWindow);
    }

    /**
     * 强制关闭指定缓存同步
     */
    public void stopSync(String cacheName) {
        if (!existsWatchers(cacheName)) {
            throw new IllegalArgumentException("缓存不存在" + cacheName);
        }
        watchersRegistrar.getCacheProxy(cacheName).stopSync();
    }

    /**
     * 按 key 失效
     */
    public void invalidate(String cacheName, Object key) {
        requireWatchers(cacheName);
        watchersRegistrar.invalidate(cacheName, key);
    }

    /**
     * 按 key 失效，批量
     */
    public void invalidateAll(String cacheName, Iterable<?> keys) {
        requireWatchers(cacheName);
        watchersRegistrar.invalidateAll(cacheName, keys);
    }

    /**
     * 清空缓存
     */
    public void clearCache(String cacheName) {
        Objects.requireNonNull(cacheName, "cacheName must not be null");
        if (!existsWatchers(cacheName)) {
            throw new IllegalArgumentException("cache not watched: " + cacheName);
        }
        watchersRegistrar.clearCache(cacheName);
    }

    /**
     * 清空全部缓存
     */
    public void clearAll() {
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.clearCache(cacheName);
        }
    }

    /**
     * 清空过期缓存
     */
    public void cleanUp(String cacheName) {
        requireWatchers(cacheName);
        watchersRegistrar.cleanUp(cacheName);
    }

    /**
     * 清空过期缓存，批量
     */
    public void cleanUpAll() {
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.cleanUp(cacheName);
        }
    }

    /**
     * 移除缓存监控
     */
    public void removeWatchers(String cacheName) {
        Objects.requireNonNull(cacheName, "cacheName must not be null");
        watchersRegistrar.removeWatchers(cacheName);
    }

    /**
     * 移除缓存监控，批量
     */
    public void removeAllWatchers() {
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.removeWatchers(cacheName);
        }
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

    private CacheSnapshot toSnapshot(Watchers watchers) {
        String cacheName = watchers.getName();
        CacheStatsSnapshot stats = null;
        try {
            stats = watchersRegistrar.getStats(cacheName);
        } catch (RuntimeException e) {
            log.warn("failed to read cache stats, cacheName={}", cacheName, e);
        }
        return new CacheSnapshot(
                cacheName,
                resolveCacheKind(watchers),
                watchers.getSize(),
                watchers.getConfig(),
                stats
        );
    }

    private static String resolveCacheKind(Watchers watchers) {
        if (watchers instanceof CaffeineWatchers) {
            return "caffeine";
        }
        if (watchers instanceof GuavaWatchers) {
            return "guava";
        }
        return "unknown";
    }

}
