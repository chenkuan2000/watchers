package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;
import com.chenkuan.watchers.copy.task.CacheCamp;

import java.time.Duration;
import java.util.Map;

/**
 * 探针镜像：只记录模板调用了哪些同步步骤，不接触真实缓存。
 * 供 {@link SyncTemplateFactory} 在启动期校验枚举参数与模板实现是否一致。
 * <p>
 * 覆写所有会被模板调用的公开方法，记录调用标记；返回空实现避免触碰真实实例。
 *
 * @author chenkuan
 */
final class ProbeMirror extends AbstractCacheMirror {

    boolean dualWrite;
    boolean capture;
    boolean copySnapshot;
    boolean awaitWindow;
    boolean exclusiveCopy;
    boolean tripleWrite;

    /**
     * flushBuffer 调用次数：REALTIME 系列应为 2（拷贝后首刷 + 收尾二刷）
     */
    int flushCount;

    ProbeMirror(CacheSyncMode mode) {
        super(new CacheCamp("probe", new CacheConfig(), mode, Duration.ZERO, null));
    }

    @Override
    public void startDualWrite() {
        dualWrite = true;
    }

    @Override
    public void startCapture() {
        capture = true;
    }

    @Override
    public void stopDualWrite() {
    }

    @Override
    public void copyEntries() {
        copySnapshot = true;
    }

    @Override
    public void flushBuffer() {
        flushCount++;
    }

    @Override
    public void enableTripleWrite() {
        tripleWrite = true;
    }

    @Override
    public void discardBuffer() {
    }

    @Override
    public void runExclusiveCopy(Runnable action) {
        exclusiveCopy = true;
        action.run();
    }

    @Override
    public void awaitSyncWindow() {
        awaitWindow = true;
    }

    @Override
    public void replaceCache() {
    }

    @Override
    protected void putToNewWithTtl(Object key, Object value, long remainingMillis) {
    }

    @Override
    protected long bufferTtlBaselineMillis() {
        return -1L;
    }

    @Override
    protected void putToNew(Object key, Object value) {
    }

    @Override
    protected void putAllToNew(Map<? extends Object, ? extends Object> map) {
    }

    @Override
    protected void invalidateNew(Object key) {
    }

    @Override
    protected void invalidateAllNew(Iterable<?> keys) {
    }

    @Override
    protected void invalidateAllNew() {
    }
}
