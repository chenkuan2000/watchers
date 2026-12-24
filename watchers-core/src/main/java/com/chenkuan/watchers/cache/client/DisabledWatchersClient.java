package com.chenkuan.watchers.cache.client;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheSnapshot;
import com.chenkuan.watchers.CacheStatsSnapshot;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.SyncTaskInfo;
import com.chenkuan.watchers.WatchersClient;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 降级实现：未添加 {@code @EnableCacheWatchers} 或 {@code watchers.enable=false} 时生效。
 * <p>
 * 所有查询返回空数据，所有调控为空操作，永不抛异常。
 * 存在的意义是让使用方可以无条件注入 {@link WatchersClient}，
 * 而不是在自己的业务代码里判断开关是否打开。
 * <p>
 * 把这些空实现独立成类（而不是在真实实现里到处判空）的好处：
 * 真实实现 {@link WatchersManager} 不必反复写 {@code if (未启用) return 空}，
 * 两条路径各自纯粹，也便于测试。
 *
 * @author chenkuan
 */
public class DisabledWatchersClient implements WatchersClient {

    public static final DisabledWatchersClient INSTANCE = new DisabledWatchersClient();

    @Override
    public CacheSnapshot getSnapshot(String cacheName) {
        return null;
    }

    @Override
    public List<CacheSnapshot> listSnapshots() {
        return Collections.emptyList();
    }

    @Override
    public CacheConfig getConfig(String cacheName) {
        return null;
    }

    @Override
    public List<CacheConfig> listConfigs() {
        return Collections.emptyList();
    }

    @Override
    public Long getSize(String cacheName) {
        return null;
    }

    @Override
    public Map<String, Long> getSizes() {
        return Collections.emptyMap();
    }

    @Override
    public CacheStatsSnapshot getStats(String cacheName) {
        return null;
    }

    @Override
    public Map<String, CacheStatsSnapshot> getStats() {
        return Collections.emptyMap();
    }

    @Override
    public String getCacheKind(String cacheName) {
        return null;
    }

    @Override
    public Set<String> listCacheNames() {
        return Collections.emptySet();
    }

    @Override
    public int count() {
        return 0;
    }

    @Override
    public boolean existsWatchers(String cacheName) {
        return false;
    }

    @Override
    public SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig, CacheSyncMode mode) {
        return null;
    }

    @Override
    public SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig,
                                     CacheSyncMode mode, Duration syncWindow) {
        return null;
    }

    @Override
    public void invalidate(String cacheName, Object key) {
        // 降级态：空操作
    }

    @Override
    public void invalidateAll(String cacheName, Iterable<?> keys) {
        // 降级态：空操作
    }

    @Override
    public void clearCache(String cacheName) {
        // 降级态：空操作
    }

    @Override
    public void clearAll() {
        // 降级态：空操作
    }

    @Override
    public void cleanUp(String cacheName) {
        // 降级态：空操作
    }

    @Override
    public void cleanUpAll() {
        // 降级态：空操作
    }

    @Override
    public void removeWatchers(String cacheName) {
        // 降级态：空操作
    }

    @Override
    public void removeAllWatchers() {
        // 降级态：空操作
    }
}