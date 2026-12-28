package com.chenkuan.watchers;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Policy;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import org.checkerframework.checker.index.qual.NonNegative;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.checkerframework.checker.nullness.qual.PolyNull;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Function;

/**
 * @author chenkuan
 */

public class Caffeine3CacheProxy extends AbstractCaffeineCacheProxy implements Cache<Object, Object>{

    private volatile Cache<Object, Object> cache;

    @SuppressWarnings("unchecked")
    public Caffeine3CacheProxy(Cache<?, ?> cache) {
        this.cache = (Cache<Object, Object>) cache;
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
    public @Nullable Object getIfPresent(Object var1) {
        return cache.getIfPresent(var1);
    }

    @Override
    public @PolyNull Object get(Object var1, Function<? super Object, ?> var2) {
        //loader 回调里的镜像回填是写语义：整体持切换屏障读锁，防止「旧 loader 在切换后回填」
        return runWrite(() -> {
            if (!sync) {
                return cache.get(var1, var2);
            }
            return cache.get(var1, key -> {
                Object value = var2.apply(key);
                if (value != null) {
                    mirrorPut(key, value);
                }
                return value;
            });
        });
    }

    @Override
    public Map<Object, Object> getAllPresent(Iterable<?> var1) {
        return cache.getAllPresent(var1);
    }

    @Override
    public Map<Object, Object> getAll(Iterable<?> var1, Function<? super Set<?>, ? extends Map<?, ?>> var2) {
        return runWrite(() -> {
            if (!sync) {
                return cache.getAll(var1, var2);
            }
            return cache.getAll(var1, keys -> {
                Map<?, ?> loaded = var2.apply(keys);
                if (loaded != null && !loaded.isEmpty()) {
                    mirrorPutAll(loaded);
                }
                return loaded;
            });
        });
    }

    @Override
    public void put(Object var1, Object var2) {
        runWrite(() -> {
            cache.put(var1, var2);
            if (this.sync) {
                mirrorPut(var1, var2);
            }
        });
    }

    @Override
    public void putAll(Map<?, ?> var1) {
        runWrite(() -> {
            cache.putAll(var1);
            if (this.sync) {
                mirrorPutAll(var1);
            }
        });
    }

    @Override
    public void invalidate(Object var1) {
        runWrite(() -> {
            cache.invalidate(var1);
            if (this.sync) {
                mirrorInvalidate(var1);
            }
        });
    }

    @Override
    public void invalidateAll(Iterable<?> var1) {
        runWrite(() -> {
            cache.invalidateAll(var1);
            if (this.sync) {
                mirrorInvalidateAll(var1);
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
    public @NonNegative long estimatedSize() {
        return cache.estimatedSize();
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
    public Policy<Object, Object> policy() {
        return cache.policy();
    }

    public Cache<Object, Object> getCache() {
        return cache;
    }

    @Override
    public Boolean isRecordingStats() {
        //编译期即 3.x API，直接调用，无需反射
        return cache.policy().isRecordingStats();
    }

    @Override
    public int cacheVersion() {
        return 3;
    }
}
