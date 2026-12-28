package com.chenkuan.watchers.copy.task;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;
import com.chenkuan.watchers.copy.template.SyncTemplateFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * 缓存同步任务。
 * <p>
 * 对外可见的状态、时间戳与失败原因合并为不可变快照 {@link Snapshot}，
 * 通过单个 volatile 引用一次性发布：查询线程读到的永远是同一时刻的完整状态，
 * 不会出现「RUNNING + startTime==0」或「SUCCESS + finishTime==0」。
 * <p>
 * 对外读取请使用 {@link #getSnapshot()} 一次性取走完整快照；便捷 getter 仅为兼容内部调用。
 *
 * @author kuan
 */
public class SyncTask {

    private static final Logger log = LoggerFactory.getLogger(SyncTask.class);

    private final String id;
    private final CacheCamp cacheCamp;

    /**
     * 是否需要进入线程池执行（含拷贝存量或等待窗口）。
     * 构造时依据请求的模式与窗口一次性判定，后续不再变化
     */
    private final boolean pooled;

    private final long createTime;

    /**
     * 对外可见状态的一致快照，所有状态迁移都以整体替换的方式发布
     */
    private volatile Snapshot snapshot;

    /**
     * 内部使用：同步时创建的镜像
     */
    private volatile AbstractCacheMirror mirror;

    public SyncTask(CacheCamp cacheCamp) {
        this.id = UUID.randomUUID().toString().replace("-", "");
        this.cacheCamp = cacheCamp;
        this.pooled = CacheCampUtils.requiresPool(cacheCamp);
        this.createTime = System.currentTimeMillis();
        this.snapshot = new Snapshot(SyncTaskStatus.WAITING, 0L, 0L, null);
    }

    public String getId() {
        return id;
    }

    public CacheCamp getCacheCamp() {
        return cacheCamp;
    }

    public long getCreateTime() {
        return createTime;
    }

    /**
     * 该任务是否必须进入线程池执行
     */
    public boolean isPooled() {
        return pooled;
    }

    /**
     * 当前的一致快照：状态、时间戳、失败原因来自同一次发布
     */
    public Snapshot getSnapshot() {
        return snapshot;
    }

    public AbstractCacheMirror getMirror() {
        return mirror;
    }

    public SyncTaskStatus getStatus() {
        return snapshot.getStatus();
    }

    public long getStartTime() {
        return snapshot.getStartTime();
    }

    public long getFinishTime() {
        return snapshot.getFinishTime();
    }

    public String getFailureMessage() {
        return snapshot.getFailureMessage();
    }

    /**
     * 拒绝任务（排队已满或容器关闭）：不执行同步，直接标记失败并记录原因
     */
    public void reject(String reason) {
        this.snapshot = new Snapshot(SyncTaskStatus.FAILED, 0L, System.currentTimeMillis(), reason);
    }

    public void execute() {
        long start = System.currentTimeMillis();
        this.snapshot = new Snapshot(SyncTaskStatus.RUNNING, start, 0L, null);
        try {
            //数据预处理：定稿同步模式（窗口为 0 则退化）+ 懒创建缓存实例
            CacheCampUtils.init(cacheCamp);

            //创建镜像并按生效模式取模板执行：拷贝、双写、预热窗口都由模板骨架编排
            mirror = CacheCampUtils.createMirror(cacheCamp);
            SyncTemplateFactory.get(cacheCamp.getMode()).execute(mirror);
            this.snapshot = new Snapshot(SyncTaskStatus.SUCCESS, start, System.currentTimeMillis(), null);
        } catch (Throwable t) {
            String message = t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : ": " + t.getMessage());
            this.snapshot = new Snapshot(SyncTaskStatus.FAILED, start, System.currentTimeMillis(), message);
            //先记日志再清理：清理动作自身失败也不能掩盖原始异常
            log.error("同步失败! id={}", id, t);
            abortMirror();
            if (t instanceof RuntimeException) {
                throw (RuntimeException) t;
            }
            throw new IllegalStateException("同步失败! id=" + id, t);
        }
    }

    /**
     * 失败回滚：摘除旧代理上的双写。init 失败时 oldProxy 可能为 null，
     * 且清理自身的异常不能覆盖原始异常
     */
    private void abortMirror() {
        try {
            if (cacheCamp == null || cacheCamp.getOldProxy() == null) {
                return;
            }
            cacheCamp.getOldProxy().stopSync();
        } catch (RuntimeException e) {
            log.warn("清理双写失败 id={}", id, e);
        }
    }

    /**
     * 任务对外可见状态的不可变快照：状态、时间戳、失败原因作为一个整体发布
     */
    public static final class Snapshot {
        private final SyncTaskStatus status;
        private final long startTime;
        private final long finishTime;
        private final String failureMessage;

        public Snapshot(SyncTaskStatus status, long startTime, long finishTime, String failureMessage) {
            this.status = status;
            this.startTime = startTime;
            this.finishTime = finishTime;
            this.failureMessage = failureMessage;
        }

        public SyncTaskStatus getStatus() {
            return status;
        }

        public long getStartTime() {
            return startTime;
        }

        public long getFinishTime() {
            return finishTime;
        }

        public String getFailureMessage() {
            return failureMessage;
        }
    }
}
