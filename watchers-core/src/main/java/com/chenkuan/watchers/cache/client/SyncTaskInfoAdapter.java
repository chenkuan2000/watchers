package com.chenkuan.watchers.cache.client;

import com.chenkuan.watchers.SyncStatus;
import com.chenkuan.watchers.SyncTaskInfo;
import com.chenkuan.watchers.copy.task.SyncTask;
import com.chenkuan.watchers.copy.task.SyncTaskStatus;

/**
 * 把内部 {@link SyncTask} 适配成对外的 {@link SyncTaskInfo}。
 * <p>
 * 这里是<b>活视图</b>：不缓存任何状态，每次读取都转发到内部任务对象，
 * 因为任务在后台线程执行、状态由 volatile 更新，
 * 若在此处做快照，调用方轮询将永远读不到终态变化。
 *
 * @author chenkuan
 */
class SyncTaskInfoAdapter implements SyncTaskInfo {

    private final SyncTask task;

    SyncTaskInfoAdapter(SyncTask task) {
        this.task = task;
    }

    @Override
    public String getId() {
        return task.getId();
    }

    @Override
    public String getCacheName() {
        return task.getCacheName();
    }

    @Override
    public SyncStatus getStatus() {
        return toSyncStatus(task.getStatus());
    }

    @Override
    public boolean isFinished() {
        SyncStatus status = getStatus();
        return status == SyncStatus.SUCCESS || status == SyncStatus.FAILED;
    }

    @Override
    public boolean isSuccess() {
        return getStatus() == SyncStatus.SUCCESS;
    }

    @Override
    public long getCreateTime() {
        return task.getCreateTime();
    }

    @Override
    public long getStartTime() {
        return task.getStartTime();
    }

    @Override
    public long getFinishTime() {
        return task.getFinishTime();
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