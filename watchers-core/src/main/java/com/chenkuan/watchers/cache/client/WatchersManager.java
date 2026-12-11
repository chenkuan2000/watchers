package com.chenkuan.watchers.cache.client;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheSnapshot;
import com.chenkuan.watchers.CacheStatsSnapshot;
import com.chenkuan.watchers.copy.CacheSyncMode;
import com.chenkuan.watchers.copy.CacheSyncService;
import com.chenkuan.watchers.copy.task.SyncTask;
import com.chenkuan.watchers.watchers.CaffeineWatchers;
import com.chenkuan.watchers.watchers.GuavaWatchers;
import com.chenkuan.watchers.watchers.Watchers;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * <p>
 * 本类的 Bean <b>始终存在</b>，不受 {@code @EnableCacheWatchers} 与 {@code watchers.enable} 影响：
 * 未开启或已关闭时以「降级态」运行：所有方法都不产生副作用，
 * 查询类返回空数据（{@code null}、空集合、{@code 0}、{@code false}），调控类为空操作。
 * 这样使用方可以无条件注入本类，不会因为开关关闭而启动失败。
 *
 * @author chenkuan
 */

public class WatchersManager {

    private static final Logger log = LoggerFactory.getLogger(WatchersManager.class);

    /**
     * 未启用时为 {@code null}，表示降级态。
     */
    private final WatchersRegistrar watchersRegistrar;

    /**
     * 未启用时为 {@code null}，表示降级态。
     */
    private final CacheSyncService cacheSyncService;

    public WatchersManager(WatchersRegistrar watchersRegistrar, CacheSyncService cacheSyncService) {
        this.watchersRegistrar = Objects.requireNonNull(watchersRegistrar, "watchersRegistrar");
        this.cacheSyncService = Objects.requireNonNull(cacheSyncService, "cacheSyncService");
    }

    private WatchersManager() {
        this.watchersRegistrar = null;
        this.cacheSyncService = null;
    }

    /**
     * 降级态实例：所有查询返回空数据，所有调控操作为空操作，不会产生任何副作用。
     */
    public static WatchersManager disabled() {
        return new WatchersManager();
    }

    /**
     * 获取单个缓存监控快照；未启用时返回 {@code null}
     */
    public CacheSnapshot getDashboard(String cacheName) {
        if (watchersRegistrar == null) {
            return null;
        }
        return getSnapshot(cacheName);
    }

    /**
     * 获取全部缓存监控快照；未启用时返回空列表
     */
    public List<CacheSnapshot> getDashboard() {
        if (watchersRegistrar == null) {
            return Collections.emptyList();
        }
        return listSnapshots();
    }

    /**
     * 获取单个缓存监控快照；未启用时返回 {@code null}
     */
    public CacheSnapshot getSnapshot(String cacheName) {
        if (watchersRegistrar == null) {
            return null;
        }
        Watchers watchers = findWatchers(cacheName);
        return watchers == null ? null : toSnapshot(watchers);
    }

    /**
     * 获取全部缓存监控快照；未启用时返回空列表。
     */
    public List<CacheSnapshot> listSnapshots() {
        if (watchersRegistrar == null) {
            return Collections.emptyList();
        }
        return getWatchers().values().stream()
                .map(this::toSnapshot)
                .collect(Collectors.toList());
    }

    /**
     * 获取单个缓存配置；未启用时返回 {@code null}
     */
    public CacheConfig getConfig(String cacheName) {
        if (watchersRegistrar == null) {
            return null;
        }
        Watchers watchers = findWatchers(cacheName);
        return watchers == null ? null : watchers.getConfig();
    }

    /**
     * 获取全部缓存配置；未启用时返回空列表
     */
    public List<CacheConfig> listConfigs() {
        if (watchersRegistrar == null) {
            return Collections.emptyList();
        }
        return getWatchers().values().stream()
                .map(Watchers::getConfig)
                .collect(Collectors.toList());
    }

    /**
     * 获取单个缓存当前条目数；未启用时返回 {@code null}
     */
    public Long getSize(String cacheName) {
        if (watchersRegistrar == null) {
            return null;
        }
        Watchers watchers = findWatchers(cacheName);
        return watchers == null ? null : watchers.getSize();
    }

    /**
     * 获取全部缓存当前条目数，key 为缓存名；未启用时返回空 Map
     */
    public Map<String, Long> getSizes() {
        if (watchersRegistrar == null) {
            return Collections.emptyMap();
        }
        Map<String, Long> sizes = new LinkedHashMap<>();
        for (Map.Entry<String, Watchers> entry : getWatchers().entrySet()) {
            sizes.put(entry.getKey(), entry.getValue().getSize());
        }
        return Collections.unmodifiableMap(sizes);
    }

    /**
     * 获取单个缓存统计；未启用或未开启 recordStats 时返回 {@code null}
     */
    public CacheStatsSnapshot getStats(String cacheName) {
        if (watchersRegistrar == null || cacheName == null) {
            return null;
        }
        if (findWatchers(cacheName) == null) {
            return null;
        }
        return watchersRegistrar.getStats(cacheName);
    }

    /**
     * 获取全部缓存统计，key 为缓存名；未启用时返回空 Map
     */
    public Map<String, CacheStatsSnapshot> getStats() {
        if (watchersRegistrar == null) {
            return Collections.emptyMap();
        }
        Map<String, CacheStatsSnapshot> stats = new LinkedHashMap<>();
        for (String cacheName : listCacheNames()) {
            stats.put(cacheName, watchersRegistrar.getStats(cacheName));
        }
        return Collections.unmodifiableMap(stats);
    }


    /**
     * 缓存实现类型：caffeine / guava / unknown；未启用时返回 {@code null}
     */
    public String getCacheKind(String cacheName) {
        if (watchersRegistrar == null) {
            return null;
        }
        Watchers watchers = findWatchers(cacheName);
        return watchers == null ? null : resolveCacheKind(watchers);
    }

    /**
     * 列出全部已监控缓存名；未启用时返回空集合
     */
    public Set<String> listCacheNames() {
        if (watchersRegistrar == null) {
            return Collections.emptySet();
        }
        return Collections.unmodifiableSet(getWatchers().keySet());
    }

    /**
     * 已监控缓存数量；未启用时返回 {@code 0}
     */
    public int count() {
        if (watchersRegistrar == null) {
            return 0;
        }
        return getWatchers().size();
    }

    /**
     * 获取全部 CacheWatchers（只读视图）；未启用时返回空 Map
     */
    public Map<String, Watchers> getWatchers() {
        if (watchersRegistrar == null) {
            return Collections.emptyMap();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(watchersRegistrar.getWatchers()));
    }

    /**
     * 获取指定 CacheWatchers；未启用或不存在时返回 {@code null}
     */
    public Watchers getWatchers(String cacheName) {
        if (watchersRegistrar == null || cacheName == null) {
            return null;
        }
        return watchersRegistrar.getWatchers(cacheName);
    }

    /**
     * 按新配置热替换缓存实例；未启用时为空操作
     */
    public void replaceCache(String cacheName, CacheConfig cacheConfig) {
        if (watchersRegistrar == null) {
            return;
        }
        Objects.requireNonNull(cacheConfig, "cacheConfig must not be null");
        watchersRegistrar.replaceCache(cacheName, cacheConfig);
    }

    /**
     * 替换缓存；未启用时为空操作
     */
    public SyncTask cacheReplace(String cacheName,
                                 CacheConfig newCacheConfig,
                                 CacheSyncMode mode,
                                 Duration syncWindow) {
        if (watchersRegistrar == null || cacheSyncService == null) {
            return null;
        }
        Objects.requireNonNull(newCacheConfig, "newCacheConfig must not be null");
        return cacheSyncService.syncReplace(cacheName, newCacheConfig, mode, syncWindow);
    }

    /**
     * 强制关闭指定缓存同步；未启用时为空操作
     */
    public void stopSync(String cacheName) {
        if (watchersRegistrar == null) {
            return;
        }
        watchersRegistrar.getCacheProxy(cacheName).stopSync();
    }

    /**
     * 按 key 失效；未启用时为空操作
     */
    public void invalidate(String cacheName, Object key) {
        if (watchersRegistrar == null) {
            return;
        }
        watchersRegistrar.invalidate(cacheName, key);
    }

    /**
     * 按 key 失效，批量；未启用时为空操作
     */
    public void invalidateAll(String cacheName, Iterable<?> keys) {
        if (watchersRegistrar == null) {
            return;
        }
        watchersRegistrar.invalidateAll(cacheName, keys);
    }

    /**
     * 清空缓存；未启用时为空操作
     */
    public void clearCache(String cacheName) {
        if (watchersRegistrar == null) {
            return;
        }
        watchersRegistrar.clearCache(cacheName);
    }

    /**
     * 清空全部缓存；未启用时为空操作
     */
    public void clearAll() {
        if (watchersRegistrar == null) {
            return;
        }
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.clearCache(cacheName);
        }
    }

    /**
     * 清空过期缓存；未启用时为空操作
     */
    public void cleanUp(String cacheName) {
        if (watchersRegistrar == null) {
            return;
        }
        watchersRegistrar.cleanUp(cacheName);
    }

    /**
     * 清空过期缓存，批量；未启用时为空操作
     */
    public void cleanUpAll() {
        if (watchersRegistrar == null) {
            return;
        }
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.cleanUp(cacheName);
        }
    }

    /**
     * 移除缓存监控；未启用时为空操作
     */
    public void removeWatchers(String cacheName) {
        if (watchersRegistrar == null) {
            return;
        }
        watchersRegistrar.removeWatchers(cacheName);
    }

    /**
     * 移除缓存监控，批量；未启用时为空操作
     */
    public void removeAllWatchers() {
        if (watchersRegistrar == null) {
            return;
        }
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.removeWatchers(cacheName);
        }
    }

    /**
     * 判断 CacheWatchers 是否存在；未启用时返回 {@code false}
     */
    public boolean existsWatchers(String cacheName) {
        if (watchersRegistrar == null) {
            return false;
        }
        return cacheName != null && watchersRegistrar.existsWatchers(cacheName);
    }

    /**
     * 未启用时返回 {@code null}；启用但该缓存未纳管时同样返回 {@code null}。
     */
    private Watchers findWatchers(String cacheName) {
        if (cacheName == null) {
            return null;
        }
        return getWatchers(cacheName);
    }

    private CacheSnapshot toSnapshot(Watchers watchers) {
        String cacheName = watchers.getName();
        CacheStatsSnapshot stats = null;
        if (watchersRegistrar != null) {
            try {
                stats = watchersRegistrar.getStats(cacheName);
            } catch (RuntimeException e) {
                log.warn("failed to read cache stats, cacheName={}", cacheName, e);
            }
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
