package com.chenkuan.watchers;

/**
 * 热替换任务的只读视图。
 * <p>
 * 为什么不直接对外暴露内部的 {@code SyncTask}：那个类持有 {@code CacheCamp}、
 * {@code CacheMirror} 等实现细节，暴露出去会让使用方被动依赖内部结构，
 * 内部一旦调整就会破坏兼容性。
 * <p>
 * <b>这是一个活视图</b>，不是快照：任务在后台线程执行，每次调用 {@link #getStatus()}
 * 都会读到最新状态。调用方可以通过轮询它来等待终态：
 * <pre>{@code
 * while (!task.isFinished()) { ... }
 * }</pre>
 *
 * @author chenkuan
 */
public interface SyncTaskInfo {

    /**
     * 任务唯一标识。
     */
    String getId();

    /**
     * 该任务作用的缓存名。
     */
    String getCacheName();

    /**
     * 当前状态（实时读取）。
     */
    SyncStatus getStatus();

    /**
     * 是否已经结束（无论成功或失败）。
     */
    boolean isFinished();

    /**
     * 是否成功。
     */
    boolean isSuccess();

    /**
     * 任务提交时间戳（毫秒）。
     */
    long getCreateTime();

    /**
     * 任务开始执行时间戳（毫秒）；未开始时为 {@code 0}。
     */
    long getStartTime();

    /**
     * 任务结束时间戳（毫秒）；未结束时为 {@code 0}。
     */
    long getFinishTime();

    /**
     * 失败原因；仅 {@link SyncStatus#FAILED} 时非 {@code null}。
     * <p>
     * 异步任务失败后，调用方如果只能拿到「失败了」而不知道原因，
     * 排查成本会很高，所以这里把异常摘要一并暴露。
     */
    String getFailureMessage();
}