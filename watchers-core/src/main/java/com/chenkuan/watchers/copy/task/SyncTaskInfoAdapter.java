package com.chenkuan.watchers.copy.task;

import com.chenkuan.watchers.SyncStatus;
import com.chenkuan.watchers.SyncTaskInfo;

/**
 * 把内部 {@link SyncTask} 适配成对外的 {@link SyncTaskInfo}。
 * <p>
 * 这里是<b>活视图</b>：不缓存任何状态，每次读取都转发到内部任务对象，
 * 因为任务在后台线程执行、状态由 volatile 更新，
 * 若在此处做快照，调用方轮询将永远读不到终态变化。
 * <p>
 * 每次读取都取内部任务的同一个不可变 {@link SyncTask.Snapshot}
 * （状态 + 时间戳 + 失败原因整体发布），避免跨方法多次读 volatile 看到撕裂状态。
 * <p>
 * 放在 {@code task} 包是为了让 {@link TaskManager} 直接对外返回 API 类型，
 * 上层（如 {@code WatchersManager}）不再需要知道 {@link SyncTask} 与适配过程。
 *
 * @author chenkuan
 */
public class SyncTaskInfoAdapter implements SyncTaskInfo {

    private final SyncTask task;

    public SyncTaskInfoAdapter(SyncTask task) {
        this.task = task;
    }

    @Override
    public String getId() {
        return task.getId();
    }

    @Override
    public String getCacheName() {
        CacheCamp cacheCamp = task.getCacheCamp();
        return cacheCamp == null ? null : cacheCamp.getCacheName();
    }

    @Override
    public SyncStatus getStatus() {
        return toSyncStatus(task.getSnapshot().getStatus());
    }

    @Override
    public boolean isFinished() {
        return isFinishedStatus(task.getSnapshot().getStatus());
    }

    @Override
    public boolean isSuccess() {
        return task.getSnapshot().getStatus() == SyncTaskStatus.SUCCESS;
    }

    @Override
    public long getCreateTime() {
        return task.getCreateTime();
    }

    @Override
    public long getStartTime() {
        return task.getSnapshot().getStartTime();
    }

    @Override
    public long getFinishTime() {
        return task.getSnapshot().getFinishTime();
    }

    @Override
    public String getFailureMessage() {
        return task.getSnapshot().getFailureMessage();
    }

    private static boolean isFinishedStatus(SyncTaskStatus status) {
        return status == SyncTaskStatus.SUCCESS || status == SyncTaskStatus.FAILED;
    }

    private static SyncStatus toSyncStatus(SyncTaskStatus status) {
        if (status == null) {
            return SyncStatus.WAITING;
        }
        switch (status) {
            case RUNNING:
                return SyncStatus.RUNNING;
            case SUCCESS:
                return SyncStatus.SUCCESS;
            case FAILED:
                return SyncStatus.FAILED;
            case WAITING:
            default:
                return SyncStatus.WAITING;
        }
    }
}
