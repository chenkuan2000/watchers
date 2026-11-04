package com.chenkuan.watchers.copy.mirror;

import com.chenkuan.watchers.copy.task.CacheCamp;
import com.github.benmanes.caffeine.cache.Cache;

import java.util.Map;
import java.util.Set;

/**
 * Caffeine 缓存同步镜像。
 *
 * @author chenkuan
 */
public class CaffeineCacheMirror extends AbstractCacheMirror {

    //这是真实的缓存实例，不要乱动，非镜像
    private final Cache<Object, Object> oldCache;

    private final Cache<Object, Object> newCache;

    @SuppressWarnings("unchecked")
    public CaffeineCacheMirror(CacheCamp cacheCamp) {
        super(cacheCamp);
        this.oldCache = (Cache<Object, Object>) cacheCamp.getOldCache();
        this.newCache = (Cache<Object, Object>) cacheCamp.getNewCache();
    }

    @Override
    protected void copyEntries() {
        Map<Object, Object> snapshot = oldCache.asMap();
        if (snapshot == null || snapshot.isEmpty()) {
            return;
        }
        newCache.putAll(snapshot);
    }

    @Override
    protected void putToNew(Object key, Object value) {
        newCache.put(key, value);
    }

    @Override
    protected void putAllToNew(Map<? extends Object, ? extends Object> map) {
        newCache.putAll(map);
    }

    @Override
    protected void invalidateNew(Object key) {
        newCache.invalidate(key);
    }

    @Override
    protected void invalidateAllNew(Iterable<?> keys) {
        newCache.invalidateAll(keys);
    }

    @Override
    protected void invalidateAllNew() {
        newCache.invalidateAll();
    }

    @Override
    protected void cleanUpBoth() {
        oldCache.cleanUp();
        newCache.cleanUp();
    }

    @Override
    protected Set<Object> keySetOfOld() {
        return oldCache.asMap().keySet();
    }

    @Override
    protected Set<Object> keySetOfNew() {
        return newCache.asMap().keySet();
    }
}
