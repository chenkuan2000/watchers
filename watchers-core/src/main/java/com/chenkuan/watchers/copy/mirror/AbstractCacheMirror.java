package com.chenkuan.watchers.copy.mirror;

import com.chenkuan.watchers.CacheMirror;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.copy.task.CacheCamp;
import com.chenkuan.watchers.copy.template.SyncTemplateFactory;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 缓存镜像：持有新旧实例，提供同步所需的原子操作（拷贝、双写、等待、驱逐、替换）。
 * 流程编排交给模式对应的同步模板，本类不做任何模式判断。
 *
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

    /**
     * 第一步从工厂取出模式对应的模板实现，然后交给模板按固定骨架逐步回调本镜像的操作。
     * <p>
     * 模式已在 {@code CacheCampUtils.init} 的预处理阶段定稿（窗口为 0 时已退化），
     * 这里不再有任何模式判断。
     */
    @Override
    public void sync() {
        SyncTemplateFactory.get(cacheCamp.getMode()).execute(this);
    }

    /**
     * 开启双写：把旧实例的新写入同步到本镜像的新实例
     */
    public void startDualWrite() {
        cacheCamp.getOldProxy().startSync(this);
    }

    /**
     * 摘除双写。无论同步成败都要执行，避免旧代理一直往新实例写
     */
    public void stopDualWrite() {
        cacheCamp.getOldProxy().stopSync();
    }

    /**
     * 等待预热窗口。窗口为 0 时模式已在预处理阶段退化为不等待的形态，
     * 因此走到这里必然有有效窗口
     */
    public void awaitSyncWindow() {
        try {
            Thread.sleep(cacheCamp.getSyncWindow().toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("同步等待失败", e);
        }
    }

    /**
     * 驱逐新实例中已过期的条目（仅废弃的实时模式使用）
     */
    public void cleanExpiredEntries() {

        //先让堆顶已经过期的key删掉，落盘
        cleanUpBoth();
        Set<Object> primaryKeys = new HashSet<>(keySetOfOld());
        Set<Object> secondaryKeys = new HashSet<>(keySetOfNew());
        secondaryKeys.removeAll(primaryKeys);
        if (!secondaryKeys.isEmpty()) {
            invalidateAllNew(secondaryKeys);
        }
    }

    /**
     * 替换缓存实例，后续读写落到新实例。只在同步全部成功后调用
     */
    public void replaceCache() {
        cacheCamp.getWatchersRegistrar().replaceCache(
                cacheCamp.getCacheName(),
                cacheCamp.getNewConfig(),
                cacheCamp.getNewCache()
        );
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

    /**
     * 拷贝旧实例当前的存量数据到新实例。由同步模板调用，故为 public
     */
    public abstract void copyEntries();

    protected abstract void putToNew(Object key, Object value);

    protected abstract void putAllToNew(Map<? extends Object, ? extends Object> map);

    protected abstract void invalidateNew(Object key);

    protected abstract void invalidateAllNew(Iterable<?> keys);

    protected abstract void invalidateAllNew();

    protected abstract void cleanUpBoth();

    protected abstract Set<Object> keySetOfOld();

    protected abstract Set<Object> keySetOfNew();
}
