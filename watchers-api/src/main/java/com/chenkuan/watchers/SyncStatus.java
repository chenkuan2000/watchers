package com.chenkuan.watchers;

/**
 * 热替换任务的执行状态。
 * <p>
 * 与内部的 {@code SyncTaskStatus} 分离，避免使用方依赖内部包；两者由实现层做映射。
 *
 * @author chenkuan
 */
public enum SyncStatus {

    /**
     * 已提交，尚未开始执行。
     */
    WAITING,

    /**
     * 正在同步数据。
     */
    RUNNING,

    /**
     * 同步完成，新缓存已生效。
     */
    SUCCESS,

    /**
     * 同步失败，老缓存继续服务。
     */
    FAILED
}