package com.chenkuan.watchers.copy.mirror;

import com.chenkuan.watchers.CacheMirror;
import com.chenkuan.watchers.copy.CacheSyncMode;
import com.chenkuan.watchers.copy.task.CacheCamp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @author chenkuan
 */
public abstract class AbstractCacheMirror implements CacheMirror<Object, Object> {

    protected final CacheCamp cacheCamp;

    protected AbstractCacheMirror(CacheCamp cacheCamp) {
        this.cacheCamp = Objects.requireNonNull(cacheCamp, "cacheCamp");
    }

    public CacheCamp getCacheCamp() {
        return cacheCamp;
    }

    public CacheSyncMode getMode() {
        return cacheCamp.getMode();
    }

    @Override
    public void sync() {
        CacheSyncMode mode = cacheCamp.getMode();
        switch (mode) {
            case SNAPSHOT:
                doSnapshot();
                break;
            case INCREMENTAL:
                doIncremental();
                break;
            case FULL:
                doFull();
                break;
            case REALTIME:
                doRealtime();
                break;
            case REALTIME_CONSISTENT:
                /*
                废弃，几乎无法维护，并发/性能/准确度/TTL判断
                核心困难点：
                1、TTL无法拷贝，堆顶即将过期的key无法处理
                2、老key被删，新key写入，并发问题无法解决。加锁后串行化已尝试，不可行，性能暴跌，吞吐不到原来的十分之一
                 */
                doRealtime();
                break;
            default:
                throw new IllegalArgumentException("unsupported sync mode: " + mode);
        }
    }

    private void doSnapshot() {

        //拷贝key
        copyEntries();

        //替换缓存实例
        replaceCache();
    }

    private void doIncremental() {

        //开启双写
        cacheCamp.getOldProxy().startSync(this);

        // 窗口期内双写新写入；到期后切换实例。可用 stopSync / 新任务覆盖的方式提前结束业务侧等待。
        Duration syncWindow = cacheCamp.getSyncWindow();
        if (syncWindow != null && !syncWindow.isNegative() && !syncWindow.isZero()) {
            try {
                Thread.sleep(syncWindow.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                cacheCamp.getOldProxy().stopSync();
                throw new IllegalStateException("同步等待失败", e);
            }
        }

        //替换缓存实例
        replaceCache();
    }

    private void doFull() {

        //开启双写
        cacheCamp.getOldProxy().startSync(this);

        //拷贝key
        copyEntries();

        //替换缓存实例
        replaceCache();
    }

    private void doRealtime() {

        //开启双写
        cacheCamp.getOldProxy().startSync(this);

        //拷贝key
        copyEntries();

        //后置校验，清理过期的key
        cleanExpiredEntries();

        //替换缓存实例
        replaceCache();
    }

    private void cleanExpiredEntries() {

        //先让堆顶已经过期的key删掉，落盘
        cleanUpBoth();
        Set<Object> primaryKeys = new HashSet<>(keySetOfOld());
        Set<Object> secondaryKeys = new HashSet<>(keySetOfNew());
        secondaryKeys.removeAll(primaryKeys);
        if (!secondaryKeys.isEmpty()) {
            invalidateAllNew(secondaryKeys);
        }
    }

    private void replaceCache() {
        cacheCamp.getWatchersRegistrar().replaceCache(
                cacheCamp.getCacheName(),
                cacheCamp.getNewConfig(),
                cacheCamp.getNewCache()
        );
        cacheCamp.getOldProxy().stopSync();
    }

    @Override
    public void afterPut(Object key, Object value) {
        putToNew(key, value);
    }

    @Override
    public void afterPutAll(Map<? extends Object, ? extends Object> map) {
        putAllToNew(map);
    }

    @Override
    public void afterInvalidate(Object key) {
        invalidateNew(key);
    }

    @Override
    public void afterInvalidateAll(Iterable<?> keys) {
        invalidateAllNew(keys);
    }

    @Override
    public void afterInvalidateAll() {
        invalidateAllNew();
    }

    protected abstract void copyEntries();

    protected abstract void putToNew(Object key, Object value);

    protected abstract void putAllToNew(Map<? extends Object, ? extends Object> map);

    protected abstract void invalidateNew(Object key);

    protected abstract void invalidateAllNew(Iterable<?> keys);

    protected abstract void invalidateAllNew();

    protected abstract void cleanUpBoth();

    protected abstract Set<Object> keySetOfOld();

    protected abstract Set<Object> keySetOfNew();
}
