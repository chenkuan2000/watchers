package com.chenkuan.watchers;


import com.google.common.cache.Cache;
import com.google.common.cache.CacheStats;
import com.google.common.collect.ImmutableMap;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;

/**
 * @author chenkuan
 */


public class Guava23CacheProxy extends AbstractGuavaCacheProxy {

    private volatile Cache<Object, Object> cache;

    @SuppressWarnings("unchecked")
    public Guava23CacheProxy(Cache<?, ?> cache) {
        this.cache = (Cache<Object, Object>) cache;
    }


    public Cache<Object, Object> getCache() {
        return cache;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void swapInstance(Object newCache) {
        this.cache = (Cache<Object, Object>) newCache;
    }

    @Override
    public Object getExample() {
        return cache;
    }

    @Override
    public Object getIfPresent(Object key) {
        return cache.getIfPresent(key);
    }

    @Override
    public Object get(Object key, Callable<?> loader) throws ExecutionException {
        //loader 回调里的镜像回填是写语义：整体持切换屏障读锁；
        //受检异常 ExecutionException 原样透传
        return runWriteChecked(() -> {
            if (!sync) {
                return cache.get(key, loader);
            }
            return cache.get(key, () -> {
                Object value = loader.call();
                if (value != null) {
                    mirrorPut(key, value);
                }
                return value;
            });
        });
    }

    @Override
    public ImmutableMap<Object, Object> getAllPresent(Iterable<?> keys) {
        return cache.getAllPresent(keys);
    }

    @Override
    public void put(Object key, Object value) {
        runWrite(() -> {
            cache.put(key, value);
            if (this.sync) {
                mirrorPut(key, value);
            }
        });
    }

    @Override
    public void putAll(Map<?, ?> m) {
        runWrite(() -> {
            cache.putAll(m);
            if (this.sync) {
                mirrorPutAll(m);
            }
        });
    }

    @Override
    public void invalidate(Object key) {
        runWrite(() -> {
            cache.invalidate(key);
            if (this.sync) {
                mirrorInvalidate(key);
            }
        });
    }

    @Override
    public void invalidateAll(Iterable<?> keys) {
        runWrite(() -> {
            cache.invalidateAll(keys);
            if (this.sync) {
                mirrorInvalidateAll(keys);
            }
        });
    }

    @Override
    public void invalidateAll() {
        runWrite(() -> {
            cache.invalidateAll();
            if (this.sync) {
                mirrorInvalidateAll();
            }
        });
    }

    @Override
    public long size() {
        return cache.size();
    }

    @Override
    public CacheStats stats() {
        return cache.stats();
    }

    @Override
    public ConcurrentMap<Object, Object> asMap() {
        return asMapView(cache.asMap());
    }

    @Override
    public void cleanUp() {
        cache.cleanUp();
    }

    @Override
    public int cacheVersion() {
        return 23;
    }
}
