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
 * <p>
 * 本类的 Bean <b>始终存在</b>，不受 {@code @EnableCacheWatchers} 与 {@code watchers.enable} 影响：
 * 未开启或已关闭时以「降级态」运行，查询类方法返回空数据（{@code null}、空集合、{@code 0}、{@code false}），
 * 调控类方法抛出 {@link IllegalStateException}。这样使用方可以无条件注入本类，
 * 不会因为开关关闭而启动失败。
 *
 * @author chenkuan
 */

public class WatchersManager {

    private static final Logger log = LoggerFactory.getLogger(WatchersManager.class);

    private static final String DISABLED_MESSAGE =
            "watchers is disabled: 需要在启动类添加 @EnableCacheWatchers，且 watchers.enable 不能为 false";

    /**
     * 未启用时为 {@code null}，表示降级态。
     */
    private final WatchersRegistrar watchersRegistrar;

    /**
     * 未启用时为 {@code null}，表示降级态。
     */
    private final CacheSyncService cacheSyncService;

    public WatchersManager(WatchersRegistrar watchersRegistrar) {
        this(watchersRegistrar, new CacheSyncService(watchersRegistrar, new TaskManager()));
    }

    public WatchersManager(WatchersRegistrar watchersRegistrar, CacheSyncService cacheSyncService) {
        this.watchersRegistrar = Objects.requireNonNull(watchersRegistrar, "watchersRegistrar");
        this.cacheSyncService = Objects.requireNonNull(cacheSyncService, "cacheSyncService");
    }

    private WatchersManager() {
        this.watchersRegistrar = null;
        this.cacheSyncService = null;
    }

    /**
     * 降级态实例：所有查询返回空数据，所有调控操作抛异常，不会产生任何副作用。
     */
    public static WatchersManager disabled() {
        return new WatchersManager();
    }

    /**
     * 当前是否已启用。未加 {@code @EnableCacheWatchers} 或 {@code watchers.enable=false} 时为 {@code false}。
     */
    public boolean isEnabled() {
        return watchersRegistrar != null;
    }

    private void checkEnabled(String operation) {
        if (!isEnabled()) {
            throw new IllegalStateException(DISABLED_MESSAGE + " (operation: " + operation + ")");
        }
    }

    /**
     * 获取单个缓存监控快照；未启用时返回 {@code null}
     */
    public CacheSnapshot getDashboard(String cacheName) {
        return getSnapshot(cacheName);
    }

    /**
     * 获取全部缓存监控快照；未启用时返回空列表
     */
    public List<CacheSnapshot> getDashboard() {
        return listSnapshots();
    }

    /**
     * 获取单个缓存监控快照；未启用时返回 {@code null}
     */
    public CacheSnapshot getSnapshot(String cacheName) {
        Watchers watchers = findWatchers(cacheName);
        if (watchers == null) {
            return null;
        }
        try {
            return toSnapshot(watchers);
        } catch (RuntimeException e) {
            log.warn("failed to build cache snapshot, cacheName={}", cacheName, e);
            return null;
        }
    }

    /**
     * 获取全部缓存监控快照；未启用时返回空列表。
     */
    public List<CacheSnapshot> listSnapshots() {
        List<CacheSnapshot> snapshots = new ArrayList<>();
        for (Watchers watchers : getWatchers().values()) {
            try {
                snapshots.add(toSnapshot(watchers));
            } catch (RuntimeException e) {
                log.warn("failed to build cache snapshot, cacheName={}", watchers.getName(), e);
            }
        }
        return snapshots;
    }

    /**
     * 获取单个缓存配置；未启用时返回 {@code null}
     */
    public CacheConfig getConfig(String cacheName) {
        Watchers watchers = findWatchers(cacheName);
        return watchers == null ? null : watchers.getConfig();
    }

    /**
     * 获取全部缓存配置；未启用时返回空列表
     */
    public List<CacheConfig> listConfigs() {
        return getWatchers().values().stream()
                .map(Watchers::getConfig)
                .collect(Collectors.toList());
    }

    /**
     * 获取单个缓存当前条目数；未启用时返回 {@code null}
     */
    public Long getSize(String cacheName) {
        Watchers watchers = findWatchers(cacheName);
        if (watchers == null) {
            return null;
        }
        try {
            return watchers.getSize();
        } catch (RuntimeException e) {
            log.warn("failed to read cache size, cacheName={}", cacheName, e);
            return null;
        }
    }

    /**
     * 获取全部缓存当前条目数，key 为缓存名；未启用时返回空 Map
     */
    public Map<String, Long> getSizes() {
        Map<String, Long> sizes = new LinkedHashMap<>();
        for (Map.Entry<String, Watchers> entry : getWatchers().entrySet()) {
            try {
                sizes.put(entry.getKey(), entry.getValue().getSize());
            } catch (RuntimeException e) {
                log.warn("failed to read cache size, cacheName={}", entry.getKey(), e);
            }
        }
        return Collections.unmodifiableMap(sizes);
    }

    /**
     * 获取单个缓存统计；未启用或未开启 recordStats 时返回 {@code null}
     */
    public CacheStatsSnapshot getStats(String cacheName) {
        if (findWatchers(cacheName) == null) {
            return null;
        }
        try {
            return watchersRegistrar.getStats(cacheName);
        } catch (RuntimeException e) {
            log.warn("failed to read cache stats, cacheName={}", cacheName, e);
            return null;
        }
    }

    /**
     * 获取全部缓存统计，key 为缓存名；未启用时返回空 Map
     */
    public Map<String, CacheStatsSnapshot> getStats() {
        Map<String, CacheStatsSnapshot> stats = new LinkedHashMap<>();
        for (String cacheName : listCacheNames()) {
            try {
                stats.put(cacheName, watchersRegistrar.getStats(cacheName));
            } catch (RuntimeException e) {
                log.warn("failed to read cache stats, cacheName={}", cacheName, e);
            }
        }
        return Collections.unmodifiableMap(stats);
    }


    /**
     * 缓存实现类型：caffeine / guava / unknown；未启用时返回 {@code null}
     */
    public String getCacheKind(String cacheName) {
        Watchers watchers = findWatchers(cacheName);
        return watchers == null ? null : resolveCacheKind(watchers);
    }

    /**
     * 列出全部已监控缓存名；未启用时返回空集合
     */
    public Set<String> listCacheNames() {
        return Collections.unmodifiableSet(getWatchers().keySet());
    }

    /**
     * 已监控缓存数量；未启用时返回 {@code 0}
     */
    public int count() {
        return getWatchers().size();
    }

    /**
     * 获取全部 CacheWatchers（只读视图）；未启用时返回空 Map
     */
    public Map<String, Watchers> getWatchers() {
        if (!isEnabled()) {
            return Collections.emptyMap();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(watchersRegistrar.getWatchers()));
    }

    /**
     * 获取指定 CacheWatchers；未启用或不存在时返回 {@code null}
     */
    public Watchers getWatchers(String cacheName) {
        if (!isEnabled() || cacheName == null) {
            return null;
        }
        return watchersRegistrar.getWatchers(cacheName);
    }

    /**
     * 按新配置热替换缓存实例；未启用时抛 {@link IllegalStateException}
     */
    public void replaceCache(String cacheName, CacheConfig cacheConfig) {
        checkEnabled("replaceCache");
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
     * 替换缓存；未启用时抛 {@link IllegalStateException}
     */
    public SyncTask cacheReplace(String cacheName,
                                 CacheConfig newCacheConfig,
                                 CacheSyncMode mode,
                                 Duration syncWindow) {
        checkEnabled("cacheReplace");
        if (!existsWatchers(cacheName)) {
            throw new IllegalArgumentException("缓存不存在" + cacheName);
        }
        if (newCacheConfig.getCacheName() == null || newCacheConfig.getCacheName().isEmpty()) {
            newCacheConfig.setCacheName(cacheName);
        }
        return cacheSyncService.syncReplace(cacheName, newCacheConfig, mode, syncWindow);
    }

    /**
     * 强制关闭指定缓存同步；未启用时抛 {@link IllegalStateException}
     */
    public void stopSync(String cacheName) {
        checkEnabled("stopSync");
        if (!existsWatchers(cacheName)) {
            throw new IllegalArgumentException("缓存不存在" + cacheName);
        }
        watchersRegistrar.getCacheProxy(cacheName).stopSync();
    }

    /**
     * 按 key 失效；未启用时抛 {@link IllegalStateException}
     */
    public void invalidate(String cacheName, Object key) {
        checkEnabled("invalidate");
        requireWatchers(cacheName);
        watchersRegistrar.invalidate(cacheName, key);
    }

    /**
     * 按 key 失效，批量；未启用时抛 {@link IllegalStateException}
     */
    public void invalidateAll(String cacheName, Iterable<?> keys) {
        checkEnabled("invalidateAll");
        requireWatchers(cacheName);
        watchersRegistrar.invalidateAll(cacheName, keys);
    }

    /**
     * 清空缓存；未启用时抛 {@link IllegalStateException}
     */
    public void clearCache(String cacheName) {
        checkEnabled("clearCache");
        Objects.requireNonNull(cacheName, "cacheName must not be null");
        if (!existsWatchers(cacheName)) {
            throw new IllegalArgumentException("cache not watched: " + cacheName);
        }
        watchersRegistrar.clearCache(cacheName);
    }

    /**
     * 清空全部缓存；未启用时为空操作
     */
    public void clearAll() {
        if (!isEnabled()) {
            return;
        }
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            try {
                watchersRegistrar.clearCache(cacheName);
            } catch (RuntimeException e) {
                // fail-open：单个缓存清理失败不阻断其余缓存
                log.warn("failed to clear cache, cacheName={}", cacheName, e);
            }
        }
    }

    /**
     * 清空过期缓存；未启用时抛 {@link IllegalStateException}
     */
    public void cleanUp(String cacheName) {
        checkEnabled("cleanUp");
        requireWatchers(cacheName);
        watchersRegistrar.cleanUp(cacheName);
    }

    /**
     * 清空过期缓存，批量；未启用时为空操作
     */
    public void cleanUpAll() {
        if (!isEnabled()) {
            return;
        }
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            try {
                watchersRegistrar.cleanUp(cacheName);
            } catch (RuntimeException e) {
                log.warn("failed to cleanUp cache, cacheName={}", cacheName, e);
            }
        }
    }

    /**
     * 移除缓存监控；未启用时为空操作
     */
    public void removeWatchers(String cacheName) {
        if (!isEnabled()) {
            return;
        }
        Objects.requireNonNull(cacheName, "cacheName must not be null");
        watchersRegistrar.removeWatchers(cacheName);
    }

    /**
     * 移除缓存监控，批量；未启用时为空操作
     */
    public void removeAllWatchers() {
        if (!isEnabled()) {
            return;
        }
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            try {
                watchersRegistrar.removeWatchers(cacheName);
            } catch (RuntimeException e) {
                log.warn("failed to remove watchers, cacheName={}", cacheName, e);
            }
        }
    }

    /**
     * 判断 CacheWatchers 是否存在；未启用时返回 {@code false}
     */
    public boolean existsWatchers(String cacheName) {
        return isEnabled() && cacheName != null && watchersRegistrar.existsWatchers(cacheName);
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
        Long size = null;
        try {
            size = watchers.getSize();
        } catch (RuntimeException e) {
            // fail-open：size 读取失败降级为 null，快照其余字段照常返回
            log.warn("failed to read cache size, cacheName={}", cacheName, e);
        }
        return new CacheSnapshot(
                cacheName,
                resolveCacheKind(watchers),
                size,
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
