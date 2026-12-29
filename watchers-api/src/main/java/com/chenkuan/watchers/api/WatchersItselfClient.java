package com.chenkuan.watchers.api;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.SyncTaskInfo;

import java.time.Duration;
import java.util.List;

/**
 * 对 Watchers 提供的能力的操作：热替换缓存实例、移除纳管、查询替换任务。
 * <p>
 * 这些方法改变的是 watchers 自身的纳管状态或其管理动作，
 * 而不是缓存里的某条数据；未启用时查询返回空数据、调控为空操作。
 *
 * @author kuan
 */
public interface WatchersItselfClient extends WatchersItselfClientEnable {

    /**
     * 以指定模式异步热替换缓存实例。未指定窗口即为 0，无双写并行期；
     * 需要并行期请使用四参重载显式传入窗口。
     *
     * @return 任务信息；未启用时返回 {@code null}
     */
    SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig, CacheSyncMode mode);

    /**
     * 异步热替换缓存实例。
     *
     * @param syncWindow 双写预热窗口；为 0（或 null/负数）时无并行期，
     *                   仅 FULL 退化为 SNAPSHOT；INCREMENTAL 按同一流程执行（开双写后立即收尾），
     *                   REALTIME / REALTIME_CONSISTENT 不退化，拷贝期靠临时缓冲保证一致
     * @return 任务信息；未启用时返回 {@code null}
     */
    SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig,
                              CacheSyncMode mode, Duration syncWindow);

    /**
     * 移除指定缓存的监控。仅停止纳管，不影响缓存本身的数据与功能。
     */
    void removeWatchers(String cacheName);

    /**
     * 移除全部缓存的监控。
     */
    void removeAllWatchers();

    /**
     * 按 id 查询热替换任务。
     * <p>
     * 热替换是异步的，提交后只能拿到当时的 {@link SyncTaskInfo}。
     * 若提交时未保存返回值，可凭任务 id 在这里找回；任务不存在或已超出保留上限时返回 {@code null}。
     * <p>
     * 返回的是活视图：状态、结束时间会随任务执行实时变化。
     *
     * @param taskId 任务 id
     * @return 任务视图；不存在时 {@code null}
     */
    SyncTaskInfo getTask(String taskId);

    /**
     * 全量查询所有热替换任务，按提交时间升序。
     * <p>
     * 包含排队中、执行中与已完成的任务。为控制内存占用，
     * 已结束的任务只保留最近若干条，未结束的任务不会被淘汰。
     *
     * @return 任务视图列表；无任务或未启用时返回空列表
     */
    List<SyncTaskInfo> listTasks();
}
