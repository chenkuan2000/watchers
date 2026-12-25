package com.chenkuan.watchers.copy.task;

import com.chenkuan.watchers.CacheMirror;
import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * 缓存同步任务
 * @author kuan
 */
@Data
public class SyncTask {

    private static final Logger log = LoggerFactory.getLogger(SyncTask.class);

    private final String id;
    private final CacheCamp cacheCamp;

    private final long createTime;
    private volatile long startTime;
    private volatile long finishTime;
    private volatile SyncTaskStatus status;
    private volatile CacheMirror<Object, Object> mirror;
    /**
     * 失败原因；成功或未结束时为 {@code null}。
     */
    private volatile String failureMessage;

    public SyncTask(CacheCamp cacheCamp) {
        this.id = UUID.randomUUID().toString().replace("-", "");
        this.cacheCamp = cacheCamp;
        status = SyncTaskStatus.WAITING;
        this.createTime = System.currentTimeMillis();
    }

    public void execute() {
        status = SyncTaskStatus.RUNNING;
        startTime = System.currentTimeMillis();
        try {

            //数据预处理：定稿同步模式（窗口为 0 则退化）+ 懒创建缓存实例
            CacheCampUtils.init(cacheCamp);

            //创建镜像并执行同步：拷贝、双写、预热窗口都由生效模式的枚举参数决定
            mirror = CacheCampUtils.createMirror(cacheCamp);
            mirror.sync();
            status = SyncTaskStatus.SUCCESS;
        } catch (Throwable t) {

            failureMessage = t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : ": " + t.getMessage());
            status = SyncTaskStatus.FAILED;
            abortMirror();
            log.error("同步失败! id={}", id, t);
            if (t instanceof RuntimeException) {
                throw (RuntimeException) t;
            }
            throw new IllegalStateException("同步失败! id=" + id, t);
        } finally {
            finishTime = System.currentTimeMillis();
        }
    }

    private void abortMirror() {
        cacheCamp.getOldProxy().stopSync();
    }
}
