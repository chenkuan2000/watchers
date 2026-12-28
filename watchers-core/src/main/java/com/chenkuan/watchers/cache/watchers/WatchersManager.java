package com.chenkuan.watchers.cache.watchers;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheEntrySnapshot;
import com.chenkuan.watchers.CacheSnapshot;
import com.chenkuan.watchers.CacheStatsSnapshot;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.SyncTaskInfo;
import com.chenkuan.watchers.api.WatchersClient;
import com.chenkuan.watchers.copy.CacheSyncService;
import com.chenkuan.watchers.watchers.CaffeineWatchers;
import com.chenkuan.watchers.watchers.GuavaWatchers;
import com.chenkuan.watchers.watchers.Watchers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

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
 * {@link WatchersClient} 的实现：查询监控信息、热替换缓存、清理与注销。
 * <p>
 * 本 Bean <b>始终注册</b>，开关是否打开由 {@link #isEnable} 决定：
 * 每个方法入口先判断该标记，未启用时直接返回空值/空操作，不触碰任何依赖。
 * 这样使用方可以无条件注入，不会因为开关关闭而启动失败，
 * 也不需要额外维护一份降级实现。
 * <p>
 * 依赖用 {@code required = false} 注入：开关关闭时 {@code watchersRegistrar}、
 * {@code cacheSyncService} 等 Bean 根本不会被注册，若按默认的必需注入会在启动期直接报错。
 * 因此{@link #isEnable} 的判定依据是「依赖是否齐全」，而不只是配置属性。
 * <p>
 * 任务相关查询统一委托给 {@link CacheSyncService}，本类不再直接依赖 TaskManager。
 *
 * @author chenkuan
 */
public class WatchersManager implements WatchersClient, InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(WatchersManager.class);


    @Autowired(required = false)
    private WatchersRegistrar watchersRegistrar;

    @Autowired(required = false)
    private CacheSyncService cacheSyncService;

    /**
     * 是否启用。依赖齐全时才为 {@code true}；开关关闭时依赖不会被注册，这里保持 {@code false}。
     */
    private volatile boolean isEnable = false;

    @Override
    public void afterPropertiesSet() {
        this.isEnable = watchersRegistrar != null && cacheSyncService != null;
        if (isEnable) {
            log.debug("watchers enabled, WatchersClient is fully functional");
        } else {
            log.info("watchers is not enabled, WatchersClient runs in degraded mode "
                    + "(queries return empty, operations are no-ops)");
        }
    }

    // ==================== 监控查询 ====================

    @Override
    public CacheSnapshot getSnapshot(String cacheName) {
        if (!isEnable) {
            return null;
        }
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        return watchers == null ? null : toSnapshot(watchers);
    }

    @Override
    public List<CacheSnapshot> listSnapshots() {
        if (!isEnable) {
            return Collections.emptyList();
        }
        return watchersRegistrar.getWatchers().values().stream()
                .map(this::toSnapshot)
                .collect(Collectors.toList());
    }

    @Override
    public CacheConfig getConfig(String cacheName) {
        if (!isEnable) {
            return null;
        }
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        return watchers == null ? null : copyConfig(watchers.getConfig());
    }

    @Override
    public List<CacheConfig> listConfigs() {
        if (!isEnable) {
            return Collections.emptyList();
        }
        return watchersRegistrar.getWatchers().values().stream()
                .map(Watchers::getConfig)
                .map(WatchersManager::copyConfig)
                .collect(Collectors.toList());
    }

    /**
     * 出口防御拷贝：返回快照，调用方修改返回值不影响内部配置
     */
    private static CacheConfig copyConfig(CacheConfig config) {
        return config == null ? null : config.copy();
    }

    @Override
    public Long getSize(String cacheName) {
        if (!isEnable) {
            return null;
        }
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        return watchers == null ? null : watchers.getSize();
    }

    @Override
    public Map<String, Long> getSizes() {
        if (!isEnable) {
            return Collections.emptyMap();
        }
        Map<String, Long> sizes = new LinkedHashMap<>();
        for (Map.Entry<String, Watchers> entry : watchersRegistrar.getWatchers().entrySet()) {
            sizes.put(entry.getKey(), entry.getValue().getSize());
        }
        return Collections.unmodifiableMap(sizes);
    }

    @Override
    public CacheStatsSnapshot getStats(String cacheName) {
        if (!isEnable || cacheName == null) {
            return null;
        }
        if (watchersRegistrar.getWatchers(cacheName) == null) {
            return null;
        }
        return watchersRegistrar.getStats(cacheName);
    }

    @Override
    public Map<String, CacheStatsSnapshot> getStats() {
        if (!isEnable) {
            return Collections.emptyMap();
        }
        Map<String, CacheStatsSnapshot> stats = new LinkedHashMap<>();
        for (String cacheName : watchersRegistrar.getWatchers().keySet()) {
            stats.put(cacheName, watchersRegistrar.getStats(cacheName));
        }
        return Collections.unmodifiableMap(stats);
    }

    @Override
    public String getCacheKind(String cacheName) {
        if (!isEnable) {
            return null;
        }
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        return watchers == null ? null : resolveCacheKind(watchers);
    }

    @Override
    public Set<String> listCacheNames() {
        if (!isEnable) {
            return Collections.emptySet();
        }
        return Collections.unmodifiableSet(watchersRegistrar.getWatchers().keySet());
    }

    @Override
    public int count() {
        if (!isEnable) {
            return 0;
        }
        return watchersRegistrar.getWatchers().size();
    }

    @Override
    public boolean existsWatchers(String cacheName) {
        if (!isEnable || cacheName == null) {
            return false;
        }
        return watchersRegistrar.existsWatchers(cacheName);
    }

    // ==================== 条目内容 ====================

    @Override
    public List<CacheEntrySnapshot> listEntries(String cacheName, Integer limit) {
        if (!isEnable || cacheName == null) {
            return Collections.emptyList();
        }
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        if (watchers == null || !watchers.isEntriesReadable()) {
            return Collections.emptyList();
        }
        try {
            return Collections.unmodifiableList(watchers.readEntries(limit));
        } catch (RuntimeException e) {
            // 读内容属于增强能力，不能因为遍历异常让调用方的整个页面失败
            log.warn("failed to read cache entries, cacheName={}", cacheName, e);
            return Collections.emptyList();
        }
    }

    @Override
    public List<CacheEntrySnapshot> listEntries(String cacheName) {
        return listEntries(cacheName, null);
    }

    // ==================== 热替换 ====================

    @Override
    public SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig, CacheSyncMode mode) {
        return cacheReplace(cacheName, newCacheConfig, mode, Duration.ZERO);
    }

    @Override
    public SyncTaskInfo cacheReplace(String cacheName,
                                     CacheConfig newCacheConfig,
                                     CacheSyncMode mode,
                                     Duration syncWindow) {
        if (!isEnable) {
            return null;
        }
        Objects.requireNonNull(newCacheConfig, "newCacheConfig must not be null");
        return cacheSyncService.syncReplace(cacheName, newCacheConfig, mode, syncWindow);
    }

    // ==================== 写入与 key 查询 ====================

    @Override
    public void add(String cacheName, Object key, Object value) {
        if (!isEnable || !watchersRegistrar.existsCacheBean(cacheName)) {
            return;
        }
        watchersRegistrar.put(cacheName, key, value);
    }

    @Override
    public void addAll(String cacheName, Map<?, ?> entries) {
        if (!isEnable || !watchersRegistrar.existsCacheBean(cacheName)) {
            return;
        }
        watchersRegistrar.putAll(cacheName, entries);
    }

    @Override
    public Set<Object> listKeys(String cacheName) {
        if (!isEnable || cacheName == null) {
            return Collections.emptySet();
        }
        Watchers watchers = watchersRegistrar.getWatchers(cacheName);
        if (watchers == null || !watchers.isEntriesReadable()) {
            return Collections.emptySet();
        }
        try {
            return watchers.readKeys();
        } catch (RuntimeException e) {
            // 与 listEntries 相同的兜底：读内容失败不能拖垮调用方
            log.warn("failed to read cache keys, cacheName={}", cacheName, e);
            return Collections.emptySet();
        }
    }

    // ==================== 失效与清理 ====================

    @Override
    public void invalidate(String cacheName, Object key) {
        if (!isEnable || !watchersRegistrar.existsCacheBean(cacheName)) {
            return;
        }
        watchersRegistrar.invalidate(cacheName, key);
    }

    @Override
    public void invalidateAll(String cacheName, Iterable<?> keys) {
        if (!isEnable || !watchersRegistrar.existsCacheBean(cacheName)) {
            return;
        }
        watchersRegistrar.invalidateAll(cacheName, keys);
    }

    @Override
    public void clearCache(String cacheName) {
        if (!isEnable || !watchersRegistrar.existsCacheBean(cacheName)) {
            return;
        }
        watchersRegistrar.clearCache(cacheName);
    }

    @Override
    public void clearAll() {
        if (!isEnable) {
            return;
        }
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.clearCache(cacheName);
        }
    }

    @Override
    public void cleanUp(String cacheName) {
        if (!isEnable || !watchersRegistrar.existsCacheBean(cacheName)) {
            return;
        }
        watchersRegistrar.cleanUp(cacheName);
    }

    @Override
    public void cleanUpAll() {
        if (!isEnable) {
            return;
        }
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.cleanUp(cacheName);
        }
    }

    // ==================== 注销 ====================

    @Override
    public void removeWatchers(String cacheName) {
        if (!isEnable) {
            return;
        }
        watchersRegistrar.removeWatchers(cacheName);
    }

    @Override
    public void removeAllWatchers() {
        if (!isEnable) {
            return;
        }
        for (String cacheName : new ArrayList<>(listCacheNames())) {
            watchersRegistrar.removeWatchers(cacheName);
        }
    }

    // ==================== 任务查询 ====================

    @Override
    public SyncTaskInfo getTask(String taskId) {
        if (!isEnable) {
            return null;
        }
        return cacheSyncService.getTask(taskId);
    }

    @Override
    public List<SyncTaskInfo> listTasks() {
        if (!isEnable) {
            return Collections.emptyList();
        }
        return cacheSyncService.listTasks();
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
                copyConfig(watchers.getConfig()),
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
