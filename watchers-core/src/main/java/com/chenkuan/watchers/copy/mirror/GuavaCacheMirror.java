package com.chenkuan.watchers.copy.mirror;

import com.chenkuan.watchers.copy.task.CacheCamp;
import com.google.common.cache.Cache;

import java.util.Map;
import java.util.Set;

/**
 * @author chenkuan
 */
public class GuavaCacheMirror extends AbstractCacheMirror {

    private final Cache<Object, Object> oldCache;
    private final Cache<Object, Object> newCache;

    @SuppressWarnings("unchecked")
    public GuavaCacheMirror(CacheCamp cacheCamp) {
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
