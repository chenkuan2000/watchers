package com.chenkuan.watchers;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 这里专门处理镜像的数据同步
 * @author chenkuan
 */
public abstract class AbstractCacheProxy {

    private static final Logger log = LoggerFactory.getLogger(AbstractCacheProxy.class);

    private volatile CacheMirror<Object, Object> mirror;

    /**
     * 是否双写
     */
    protected volatile boolean sync = false;

    public abstract void replaceCache(Object cache);

    /**
     * 获取缓存才能实例
     */
    public abstract Object getExample();

    /**
     * 注册镜像，开启双写
     */
    public void startSync(CacheMirror<Object, Object> mirror) {
        this.mirror = Objects.requireNonNull(mirror, "mirror must not be null");
        this.sync = true;
    }

    public void stopSync() {
        this.sync = false;
        this.mirror = null;
    }

    public boolean isSync() {
        return sync;
    }

    public CacheMirror<Object, Object> getMirror() {
        return mirror;
    }

    protected void runWrite(Runnable action) {
        action.run();
    }

    protected <T> T runWrite(Supplier<T> action) {
        return action.get();
    }

    protected void mirrorPut(Object key, Object value) {
        CacheMirror<Object, Object> current = this.mirror;
        if (current == null) {
            return;
        }
        try {
            current.afterPut(key, value);
        } catch (RuntimeException | Error e) {
            onMirrorFailure("afterPut", e);
        }
    }

    protected void mirrorPutAll(Map<?, ?> map) {
        CacheMirror<Object, Object> current = this.mirror;
        if (current == null) {
            return;
        }
        try {
            current.afterPutAll(map);
        } catch (RuntimeException | Error e) {
            onMirrorFailure("afterPutAll", e);
        }
    }

    protected void mirrorInvalidate(Object key) {
        CacheMirror<Object, Object> current = this.mirror;
        if (current == null) {
            return;
        }
        try {
            current.afterInvalidate(key);
        } catch (RuntimeException | Error e) {
            onMirrorFailure("afterInvalidate", e);
        }
    }

    protected void mirrorInvalidateAll(Iterable<?> keys) {
        CacheMirror<Object, Object> current = this.mirror;
        if (current == null) {
            return;
        }
        try {
            current.afterInvalidateAll(keys);
        } catch (RuntimeException | Error e) {
            onMirrorFailure("afterInvalidateAll(keys)", e);
        }
    }

    protected void mirrorInvalidateAll() {
        CacheMirror<Object, Object> current = this.mirror;
        if (current == null) {
            return;
        }
        try {
            current.afterInvalidateAll();
        } catch (RuntimeException | Error e) {
            onMirrorFailure("afterInvalidateAll()", e);
        }
    }

    /**
     * 任何失败，只打日志，不能影响对缓存实例的操作
     */
    protected void onMirrorFailure(String operation, Throwable t) {
        log.warn("watchers mirror sync failed (operation={}), business cache operation is unaffected", operation, t);
    }

    protected ConcurrentMap<Object, Object> asMapView(ConcurrentMap<Object, Object> delegate) {
        return new ConcurrentMap<Object, Object>() {
            @Override
            public Object put(Object key, Object value) {
                return runWrite(() -> {
                    Object prev = delegate.put(key, value);
                    if (sync) {
                        mirrorPut(key, value);
                    }
                    return prev;
                });
            }

            @Override
            public void putAll(Map<?, ?> m) {
                runWrite(() -> {
                    delegate.putAll(m);
                    if (sync) {
                        mirrorPutAll(m);
                    }
                });
            }

            @Override
            public Object remove(Object key) {
                return runWrite(() -> {
                    Object prev = delegate.remove(key);
                    if (sync && prev != null) {
                        mirrorInvalidate(key);
                    }
                    return prev;
                });
            }

            @Override
            public boolean remove(Object key, Object value) {
                return runWrite(() -> {
                    boolean removed = delegate.remove(key, value);
                    if (sync && removed) {
                        mirrorInvalidate(key);
                    }
                    return removed;
                });
            }

            @Override
            public void clear() {
                runWrite(() -> {
                    delegate.clear();
                    if (sync) {
                        mirrorInvalidateAll();
                    }
                });
            }

            @Override
            public Object putIfAbsent(Object key, Object value) {
                return runWrite(() -> {
                    Object prev = delegate.putIfAbsent(key, value);
                    if (sync && prev == null) {
                        mirrorPut(key, value);
                    }
                    return prev;
                });
            }

            @Override
            public boolean replace(Object key, Object oldValue, Object newValue) {
                return runWrite(() -> {
                    boolean replaced = delegate.replace(key, oldValue, newValue);
                    if (sync && replaced) {
                        mirrorPut(key, newValue);
                    }
                    return replaced;
                });
            }

            @Override
            public Object replace(Object key, Object value) {
                return runWrite(() -> {
                    Object prev = delegate.replace(key, value);
                    if (sync && prev != null) {
                        mirrorPut(key, value);
                    }
                    return prev;
                });
            }

            @Override
            public Object computeIfAbsent(Object key, Function<? super Object, ?> mappingFunction) {
                return runWrite(() -> {
                    boolean[] loaded = {false};
                    Object result = delegate.computeIfAbsent(key, k -> {
                        loaded[0] = true;
                        return mappingFunction.apply(k);
                    });
                    if (sync && loaded[0] && result != null) {
                        mirrorPut(key, result);
                    }
                    return result;
                });
            }

            @Override
            public Object computeIfPresent(Object key, BiFunction<? super Object, ? super Object, ?> remappingFunction) {
                return runWrite(() -> {
                    Object result = delegate.computeIfPresent(key, remappingFunction);
                    if (sync) {
                        if (result == null) {
                            mirrorInvalidate(key);
                        } else {
                            mirrorPut(key, result);
                        }
                    }
                    return result;
                });
            }

            @Override
            public Object compute(Object key, BiFunction<? super Object, ? super Object, ?> remappingFunction) {
                return runWrite(() -> {
                    boolean contained = delegate.containsKey(key);
                    Object result = delegate.compute(key, remappingFunction);
                    if (sync) {
                        if (result == null) {
                            if (contained) {
                                mirrorInvalidate(key);
                            }
                        } else {
                            mirrorPut(key, result);
                        }
                    }
                    return result;
                });
            }

            @Override
            public Object merge(Object key, Object value, BiFunction<? super Object, ? super Object, ?> remappingFunction) {
                return runWrite(() -> {
                    Object result = delegate.merge(key, value, remappingFunction);
                    if (sync) {
                        if (result == null) {
                            mirrorInvalidate(key);
                        } else {
                            mirrorPut(key, result);
                        }
                    }
                    return result;
                });
            }

            @Override
            public int size() {
                return delegate.size();
            }

            @Override
            public boolean isEmpty() {
                return delegate.isEmpty();
            }

            @Override
            public boolean containsKey(Object key) {
                return delegate.containsKey(key);
            }

            @Override
            public boolean containsValue(Object value) {
                return delegate.containsValue(value);
            }

            @Override
            public Object get(Object key) {
                return delegate.get(key);
            }

            @Override
            public Set<Object> keySet() {
                return delegate.keySet();
            }

            @Override
            public Collection<Object> values() {
                return delegate.values();
            }

            @Override
            public Set<Entry<Object, Object>> entrySet() {
                return delegate.entrySet();
            }

            @Override
            public boolean equals(Object o) {
                return delegate.equals(o);
            }

            @Override
            public int hashCode() {
                return delegate.hashCode();
            }

            @Override
            public Object getOrDefault(Object key, Object defaultValue) {
                return delegate.getOrDefault(key, defaultValue);
            }

            @Override
            public void forEach(BiConsumer<? super Object, ? super Object> action) {
                delegate.forEach(action);
            }

            @Override
            public void replaceAll(BiFunction<? super Object, ? super Object, ?> function) {
                runWrite(() -> {
                    delegate.replaceAll(function);
                    if (sync) {
                        mirrorPutAll(delegate);
                    }
                });
            }
        };
    }
}
