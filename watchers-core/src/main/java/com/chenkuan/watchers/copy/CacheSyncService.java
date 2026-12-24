package com.chenkuan.watchers.copy;

import com.chenkuan.watchers.CacheSyncMode;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.task.CacheCamp;
import com.chenkuan.watchers.copy.task.SyncTask;
import com.chenkuan.watchers.copy.task.TaskManager;

import java.time.Duration;
import java.util.Objects;

/**
 * @author chenkuan
 */
public class CacheSyncService {

    private static final Duration DEFAULT_SYNC_WINDOW = Duration.ofMinutes(5);

    private final WatchersRegistrar watchersRegistrar;
    private final TaskManager taskManager;

    public CacheSyncService(WatchersRegistrar watchersRegistrar, TaskManager taskManager) {
        this.watchersRegistrar = Objects.requireNonNull(watchersRegistrar, "watchersRegistrar");
        this.taskManager = Objects.requireNonNull(taskManager, "taskManager");
    }

    public SyncTask syncReplace(String cacheName,
                                CacheConfig newCacheConfig,
                                CacheSyncMode mode) {
        return syncReplace(cacheName, newCacheConfig, mode, DEFAULT_SYNC_WINDOW);
    }

    public SyncTask syncReplace(String cacheName,
                                CacheConfig newCacheConfig,
                                CacheSyncMode mode,
                                Duration syncWindow) {

        if (newCacheConfig.getCacheName() == null || newCacheConfig.getCacheName().isEmpty()) {
            newCacheConfig.setCacheName(cacheName);
        }

        CacheCamp cacheCamp = new CacheCamp(cacheName, newCacheConfig, mode, syncWindow, watchersRegistrar);
        SyncTask task = new SyncTask(cacheCamp);
        taskManager.submit(task);
        return task;
    }
}
