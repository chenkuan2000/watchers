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


public class Guava21CacheProxy extends AbstractGuavaCacheProxy {

    private Cache<Object, Object> cache;

    @SuppressWarnings("unchecked")
    public Guava21CacheProxy(Cache<?, ?> cache) {
        this.cache = (Cache<Object, Object>) cache;
    }


    public Cache<Object, Object> getCache() {
        return cache;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void replaceCache(Object newCache) {
        this.cache = (Cache<Object, Object>) newCache;
    }

    @Override
    public Object getIfPresent(Object key) {
        return cache.getIfPresent(key);
    }

    @Override
    public Object get(Object key, Callable<?> loader) throws ExecutionException {
        return cache.get(key, loader);
    }

    @Override
    public ImmutableMap<Object, Object> getAllPresent(Iterable<?> keys) {
        return cache.getAllPresent(keys);
    }

    @Override
    public void put(Object key, Object value) {
        cache.put(key, value);
    }

    @Override
    public void putAll(Map<?, ?> m) {
        cache.putAll(m);
    }

    @Override
    public void invalidate(Object key) {
        cache.invalidate(key);
    }

    @Override
    public void invalidateAll(Iterable<?> keys) {
        cache.invalidateAll(keys);
    }

    @Override
    public void invalidateAll() {
        cache.invalidateAll();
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
        return cache.asMap();
    }

    @Override
    public void cleanUp() {
        cache.cleanUp();
    }


}
