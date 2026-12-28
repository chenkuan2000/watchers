package com.chenkuan.watchers;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Policy;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import org.checkerframework.checker.index.qual.NonNegative;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Function;

/**
 * @author chenkuan
 */

public class Caffeine2CacheProxy extends AbstractCaffeineCacheProxy implements Cache<Object, Object> {

    private volatile Cache<Object, Object> cache;

    @SuppressWarnings("unchecked")
    public Caffeine2CacheProxy(Cache<?, ?> cache) {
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
    public @Nullable Object getIfPresent(@NonNull Object key) {
        return cache.getIfPresent(key);
    }

    @Override
    public @Nullable Object get(@NonNull Object key, @NonNull Function<? super Object, ?> mappingFunction) {
        //loader 回调里的镜像回填是写语义：整体持切换屏障读锁，防止「旧 loader 在切换后回填」
        return runWrite(() -> {
            if (!sync) {
                return cache.get(key, mappingFunction);
            }
            return cache.get(key, k -> {
                Object value = mappingFunction.apply(k);
                if (value != null) {
                    mirrorPut(k, value);
                }
                return value;
            });
        });
    }

    @Override
    public @NonNull Map<@NonNull Object, @NonNull Object> getAllPresent(@NonNull Iterable<@NonNull ?> keys) {
        return cache.getAllPresent(keys);
    }

    @Override
    public @NonNull Map<@NonNull Object, @NonNull Object> getAll(
            @NonNull Iterable<?> keys,
            @NonNull Function<@NonNull Iterable<?>, Map<@NonNull Object, @NonNull Object>> mappingFunction) {
        return runWrite(() -> {
            if (!sync) {
                return cache.getAll(keys, mappingFunction);
            }
            return cache.getAll(keys, k -> {
                Map<Object, Object> loaded = mappingFunction.apply(k);
                if (loaded != null && !loaded.isEmpty()) {
                    mirrorPutAll(loaded);
                }
                return loaded;
            });
        });
    }

    @Override
    public void put(@NonNull Object key, @NonNull Object value) {
        runWrite(() -> {
            cache.put(key, value);
            if (this.sync) {
                mirrorPut(key, value);
            }
        });
    }

    @Override
    public void putAll(@NonNull Map<?, ?> map) {
        runWrite(() -> {
            cache.putAll(map);
            if (this.sync) {
                mirrorPutAll(map);
            }
        });
    }

    @Override
    public void invalidate(@NonNull Object key) {
        runWrite(() -> {
            cache.invalidate(key);
            if (this.sync) {
                mirrorInvalidate(key);
            }
        });
    }

    @Override
    public void invalidateAll(@NonNull Iterable<?> keys) {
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
    public @NonNegative long estimatedSize() {
        return cache.estimatedSize();
    }

    @Override
    public @NonNull CacheStats stats() {
        return cache.stats();
    }

    @Override
    public @NonNull ConcurrentMap<@NonNull Object, @NonNull Object> asMap() {
        return asMapView(cache.asMap());
    }

    @Override
    public void cleanUp() {
        cache.cleanUp();
    }

    @Override
    public @NonNull Policy<Object, Object> policy() {
        return cache.policy();
    }

    public Cache<Object, Object> getCache() {
        return cache;
    }

    @Override
    public Boolean isRecordingStats() {
        //编译期即 2.x API，直接调用，无需反射
        return cache.policy().isRecordingStats();
    }

    @Override
    public int cacheVersion() {
        return 2;
    }
}
