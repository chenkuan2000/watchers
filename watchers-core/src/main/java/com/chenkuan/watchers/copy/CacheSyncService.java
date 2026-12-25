package com.chenkuan.watchers.copy;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.SyncTaskInfo;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.task.CacheCamp;
import com.chenkuan.watchers.copy.task.SyncTask;
import com.chenkuan.watchers.copy.task.TaskManager;
import lombok.AllArgsConstructor;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * 数据同步门面：统一收口「提交同步任务」与「查询同步任务」。
 * <p>
 * 上层（如 {@code WatchersManager}）只与这里交互，不必同时依赖
 * {@link WatchersRegistrar} 与 {@link TaskManager} 两个组件；
 * 任务的创建、提交、查询细节全部收敛在这一层。
 *
 * @author chenkuan
 */
@AllArgsConstructor
public class CacheSyncService {

    private static final Duration DEFAULT_SYNC_WINDOW = Duration.ofMinutes(5);

    private final WatchersRegistrar watchersRegistrar;
    private final TaskManager taskManager;

    /**
     * 以默认同步窗口提交热替换任务。
     */
    public SyncTaskInfo syncReplace(String cacheName,
                                    CacheConfig newCacheConfig,
                                    CacheSyncMode mode) {
        return syncReplace(cacheName, newCacheConfig, mode, DEFAULT_SYNC_WINDOW);
    }

    /**
     * 提交热替换任务并立即返回任务视图（异步执行）。
     * <p>
     * 返回 {@link SyncTaskInfo} 而不是内部的 {@link SyncTask}：
     * 调用方拿到的应当是稳定的对外契约，内部任务结构调整不应波及上层。
     */
    public SyncTaskInfo syncReplace(String cacheName,
                                    CacheConfig newCacheConfig,
                                    CacheSyncMode mode,
                                    Duration syncWindow) {
        Objects.requireNonNull(cacheName, "cacheName must not be null");
        Objects.requireNonNull(newCacheConfig, "newCacheConfig must not be null");
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(syncWindow, "syncWindow must not be null");

        if (newCacheConfig.getCacheName() == null || newCacheConfig.getCacheName().isEmpty()) {
            newCacheConfig.setCacheName(cacheName);
        }

        CacheCamp cacheCamp = new CacheCamp(cacheName, newCacheConfig, mode, syncWindow, watchersRegistrar);
        SyncTask task = new SyncTask(cacheCamp);
        taskManager.submit(task);
        return taskManager.getTask(task.getId());
    }

    /**
     * 按 id 查询同步任务；不存在时返回 {@code null}。
     */
    public SyncTaskInfo getTask(String taskId) {
        return taskManager.getTask(taskId);
    }

    /**
     * 全量查询同步任务，按提交时间升序。
     */
    public List<SyncTaskInfo> listTasks() {
        return taskManager.listTasks();
    }
}