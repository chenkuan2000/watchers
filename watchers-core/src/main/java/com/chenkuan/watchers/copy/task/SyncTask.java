package com.chenkuan.watchers.copy.task;

import com.chenkuan.watchers.AbstractCaffeineCacheProxy;
import com.chenkuan.watchers.AbstractGuavaCacheProxy;
import com.chenkuan.watchers.CacheMirror;
import com.chenkuan.watchers.copy.mirror.CaffeineCacheMirror;
import com.chenkuan.watchers.copy.mirror.GuavaCacheMirror;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * 缓存同步任务
 * @author kuan
 */
public class SyncTask {

    private static final Logger log = LoggerFactory.getLogger(SyncTask.class);

    private final String id;
    private final CacheCamp cacheCamp;

    private final long createTime;
    private volatile long startTime;
    private volatile long finishTime;
    private volatile SyncTaskStatus status;
    private volatile CacheMirror<Object, Object> mirror;

    public SyncTask(CacheCamp cacheCamp) {
        this.id = UUID.randomUUID().toString().replace("-", "");
        this.cacheCamp = cacheCamp;
        status = SyncTaskStatus.WAITING;
        this.createTime = System.currentTimeMillis();
    }

    public String getId() {
        return id;
    }

    public CacheCamp getCacheCamp() {
        return cacheCamp;
    }

    public String getCacheName() {
        return cacheCamp.getCacheName();
    }

    public CacheMirror<Object, Object> getMirror() {
        return mirror;
    }

    public long getCreateTime() {
        return createTime;
    }

    public long getStartTime() {
        return startTime;
    }

    public long getFinishTime() {
        return finishTime;
    }

    public SyncTaskStatus getStatus() {
        return status;
    }


    public void execute() {
        status = SyncTaskStatus.RUNNING;
        startTime = System.currentTimeMillis();
        try {

            //初始化所有需要的数据
            cacheCamp.init();

            //创建缓存镜像，这是一个副本对象，与老缓存实例无关
            mirror = createMirror();

            //开始数据同步，如果存在窗口期，线程可能会沉睡
            mirror.sync();
            status = SyncTaskStatus.SUCCESS;
        } catch (Throwable t) {

            status = SyncTaskStatus.FAILED;
            abortMirror();
            log.error("同步失败!id:{} Throwable:{}", id,t.toString());
            if (t instanceof RuntimeException) {
                throw (RuntimeException) t;
            }
            throw new IllegalStateException("同步失败!id: " + id, t);
        } finally {
            finishTime = System.currentTimeMillis();
        }
    }

    //创建缓存镜像，用于拷贝到新缓存
    private CacheMirror<Object, Object> createMirror() {
        if (cacheCamp.getOldProxy() instanceof AbstractCaffeineCacheProxy) {
            return new CaffeineCacheMirror(cacheCamp);
        }
        if (cacheCamp.getOldProxy() instanceof AbstractGuavaCacheProxy) {
            return new GuavaCacheMirror(cacheCamp);
        }
        throw new IllegalStateException("unsupported cache proxy type: "
                + cacheCamp.getOldProxy().getClass().getName());
    }

    private void abortMirror() {
        cacheCamp.getOldProxy().stopSync();
    }
}
