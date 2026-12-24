package com.chenkuan.watchers.cache.client;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheSnapshot;
import com.chenkuan.watchers.CacheStatsSnapshot;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.SyncTaskInfo;
import com.chenkuan.watchers.WatchersClient;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.CacheSyncService;
import com.chenkuan.watchers.copy.task.SyncTask;
import com.chenkuan.watchers.watchers.CaffeineWatchers;
import com.chenkuan.watchers.watchers.GuavaWatchers;
import com.chenkuan.watchers.watchers.Watchers;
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
 * {@link WatchersClient} 的启用态实现：查询监控信息、热替换缓存、清理与注销。
 * <p>
 * 只在 {@code watchers.enable=true}（即添加了 {@code @EnableCacheWatchers}）时被注册；
 * 未启用时由 {@link DisabledWatchersClient} 顶替。因此本类不考虑降级分支，
 * 构造参数都是必需依赖，方法体内不再出现「未启用就直接返回」的判空。
 * <p>
 * 对外的契约定义在 {@code watchers-api} 模块的 {@link WatchersClient}，
 * 使用方可以只依赖该接口，而不接触 {@code watchers-core} 及其传递的缓存适配模块。
 *
 * @author chenkuan
 */
public class WatchersManager implements WatchersClient {

    private static final Logger log = LoggerFactory.getLogger(WatchersManager.class);

    /**
     * 未指定同步窗口时的默认值：不等待双写窗口，直接切换。
     */
    private static final Duration DEFAULT_SYNC_WINDOW = Duration.ZERO;

    private final WatchersRegistrar watchersRegistrar;

    private final CacheSyncService cacheSyncService;

    public WatchersManager(WatchersRegistrar watchersRegistrar, CacheSyncService cacheSyncService) {
        this.watchersRegistrar = Objects.requireNonNull(watchersRegistrar, "watchersRegistrar");
        this.cacheSyncService = Objects.requireNonNull(cacheSyncService, "cacheSyncService");
    }

    // ==================== 监控查询 ====================

    @Override
    public CacheSnapshot getSnapshot(String cacheName) {
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        return watchers == null ? null : toSnapshot(watchers);
    }

    @Override
    public List<CacheSnapshot> listSnapshots() {
        return watchersRegistrar.getWatchers().values().stream()
                .map(this::toSnapshot)
                .collect(Collectors.toList());
    }

    @Override
    public CacheConfig getConfig(String cacheName) {
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        return watchers == null ? null : watchers.getConfig();
    }

    @Override
    public List<CacheConfig> listConfigs() {
        return watchersRegistrar.getWatchers().values().stream()
                .map(Watchers::getConfig)
                .collect(Collectors.toList());
    }

    @Override
    public Long getSize(String cacheName) {
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        return watchers == null ? null : watchers.getSize();
    }

    @Override
    public Map<String, Long> getSizes() {
        Map<String, Long> sizes = new LinkedHashMap<>();
        for (Map.Entry<String, Watchers> entry : watchersRegistrar.getWatchers().entrySet()) {
            sizes.put(entry.getKey(), entry.getValue().getSize());
        }
        return Collections.unmodifiableMap(sizes);
    }

    @Override
    public CacheStatsSnapshot getStats(String cacheName) {
        if (cacheName == null || watchersRegistrar.getWatchers(cacheName) == null) {
            return null;
        }
        return watchersRegistrar.getStats(cacheName);
    }

    @Override
    public Map<String, CacheStatsSnapshot> getStats() {
        Map<String, CacheStatsSnapshot> stats = new LinkedHashMap<>();
        for (String cacheName : watchersRegistrar.getWatchers().keySet()) {
            stats.put(cacheName, watchersRegistrar.getStats(cacheName));
        }
        return Collections.unmodifiableMap(stats);
    }

    @Override
    public String getCacheKind(String cacheName) {
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        return watchers == null ? null : resolveCacheKind(watchers);
    }

    @Override
    public Set<String> listCacheNames() {
        return Collections.unmodifiableSet(watchersRegistrar.getWatchers().keySet());
    }

    @Override
    public int count() {
        return watchersRegistrar.getWatchers().size();
    }

    @Override
    public boolean existsWatchers(String cacheName) {
        return cacheName != null && watchersRegistrar.existsWatchers(cacheName);
    }

    // ==================== 热替换 ====================

    @Override
    public SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig, CacheSyncMode mode) {
        return cacheReplace(cacheName, newCacheConfig, mode, DEFAULT_SYNC_WINDOW);
    }

    @Override
    public SyncTaskInfo cacheReplace(String cacheName,
                                     CacheConfig newCacheConfig,
                                     CacheSyncMode mode,
                                     Duration syncWindow) {
        Objects.requireNonNull(newCacheConfig, "newCacheConfig must not be null");
        SyncTask task = cacheSyncService.syncReplace(cacheName, newCacheConfig, mode, syncWindow);
        return task == null ? null : new SyncTaskInfoAdapter(task);
    }

    // ==================== 失效与清理 ====================

    @Override
    public void invalidate(String cacheName, Object key) {
        watchersRegistrar.invalidate(cacheName, key);
    }

    @Override
    public void invalidateAll(String cacheName, Iterable<?> keys) {
        watchersRegistrar.invalidateAll(cacheName, keys);
    }

    @Override
    public void clearCache(String cacheName) {
        watchersRegistrar.clearCache(cacheName);
    }

    @Override
    public void clearAll() {
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.clearCache(cacheName);
        }
    }

    @Override
    public void cleanUp(String cacheName) {
        watchersRegistrar.cleanUp(cacheName);
    }

    @Override
    public void cleanUpAll() {
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.cleanUp(cacheName);
        }
    }

    // ==================== 注销 ====================

    @Override
    public void removeWatchers(String cacheName) {
        watchersRegistrar.removeWatchers(cacheName);
    }

    @Override
    public void removeAllWatchers() {
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.removeWatchers(cacheName);
        }
    }

    // ==================== 内部辅助 ====================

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