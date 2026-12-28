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

    /**
     * 切换屏障：业务写用读锁（平时完全并行，无竞争开销），
     * 切换临界区用写锁（与所有在途写互斥）。
     * 公平锁：切换请求排队后，新到的业务写不会无限插队饿死切换。
     */
    private final java.util.concurrent.locks.ReentrantReadWriteLock switchLock =
            new java.util.concurrent.locks.ReentrantReadWriteLock(true);

    /**
     * 替换缓存实例。统一入口：在切换临界区内执行，与业务写互斥。
     * 子类只实现 {@link #swapInstance(Object)} 的原始赋值，不再各自加锁
     */
    public final void replaceCache(Object cache) {
        switchLock.writeLock().lock();
        try {
            swapInstance(cache);
        } finally {
            switchLock.writeLock().unlock();
        }
    }

    /**
     * 切换实例的原始动作（子类实例字段赋值）。
     * 只允许在持有切换写锁的临界区内调用（replaceCache / switchAtomically）
     */
    protected abstract void swapInstance(Object newCache);

    /**
     * 原子切换：在同一个写锁临界区内完成「摘双写 → 切实例 → 重建监控」，
     * 业务写要么整体落在旧实例（含双写），要么整体落在新实例，不存在丢写窗口。
     * <p>
     * 顺序说明：先摘双写再切实例——摘除后到切换前的写只落旧实例，
     * 但这段区间被写锁封闭，外部不可见；切换完成后监控重建也在锁内，
     * 监控查询不会看到「缓存消失」的中间态。
     *
     * @param newCache        新缓存实例
     * @param afterSwitch     切换后的收尾（重建 Watchers 等），在锁内执行
     */
    public final void switchAtomically(Object newCache, Runnable afterSwitch) {
        switchLock.writeLock().lock();
        try {
            stopSync();
            swapInstance(newCache);
            if (afterSwitch != null) {
                afterSwitch.run();
            }
        } finally {
            switchLock.writeLock().unlock();
        }
    }

    /**
     * 获取缓存才能实例
     */
    public abstract Object getExample();

    /**
     * 原缓存是否开启统计。由各版本代理用自身编译期 API 直接实现（Caffeine 走
     * {@code policy().isRecordingStats()}，Guava 读内部字段），
     * 上层不再做跨版本的反射嗅探；无法探测返回 {@code null}（构建器按默认开启处理）
     */
    public abstract Boolean isRecordingStats();

    /**
     * 缓存实现类型标识（如 {@code caffeine} / {@code guava}）。
     * 各版本代理在装配时即确定类型，直接返回常量，不做运行时嗅探
     */
    public abstract String cacheType();

    /**
     * 缓存实现的大版本号（如 Caffeine 2/3，Guava 21/23）。
     * 各版本代理模块编译期绑定具体版本，直接返回常量
     */
    public abstract int cacheVersion();

    // ==================== 写操作抽象声明 ====================
    // 各代理实现必须提供以下写操作，供 WatchersRegistrar 直接调用，
    // 不再经过反射（避免反射开销与异常类型语义丢失）

    /**
     * 写入单个条目（双写窗口期内同步到新实例）
     */
    public abstract void put(Object key, Object value);

    /**
     * 批量写入条目（双写窗口期内同步到新实例）
     */
    public abstract void putAll(Map<?, ?> map);

    /**
     * 按 key 失效
     */
    public abstract void invalidate(Object key);

    /**
     * 按多个 key 失效
     */
    public abstract void invalidateAll(Iterable<?> keys);

    /**
     * 全部失效（清空）
     */
    public abstract void invalidateAll();

    /**
     * 清理过期条目
     */
    public abstract void cleanUp();

    /**
     * 注册镜像，开启双写（与 {@link #stopSync()} 互斥，保证 sync 与 mirror 的赋值原子可见）
     */
    public synchronized void startSync(CacheMirror<Object, Object> mirror) {
        this.mirror = Objects.requireNonNull(mirror, "mirror must not be null");
        this.sync = true;
    }

    public synchronized void stopSync() {
        this.sync = false;
        this.mirror = null;
    }

    /**
     * 带 owner 校验的摘除：仅当当前挂上的镜像就是 {@code expected} 时才摘除。
     * <p>
     * 失败任务回滚只应摘掉自己挂上的双写；若当前镜像已属于其他任务（或未挂镜像），
     * 本调用为空操作，避免误伤在途任务。{@code expected == null} 同样无动作。
     */
    public synchronized void stopSync(CacheMirror<Object, Object> expected) {
        if (expected == null || this.mirror != expected) {
            return;
        }
        this.sync = false;
        this.mirror = null;
    }

    public boolean isSync() {
        return sync;
    }

    public CacheMirror<Object, Object> getMirror() {
        return mirror;
    }

    /**
     * 业务写统一入口：持切换屏障的读锁执行。
     * 读锁之间完全并行，只有切换临界区（写锁）会短暂互斥，
     * 保证「写旧实例 + 镜像双写」与「切实例」不会交错。
     */
    protected void runWrite(Runnable action) {
        switchLock.readLock().lock();
        try {
            action.run();
        } finally {
            switchLock.readLock().unlock();
        }
    }

    protected <T> T runWrite(Supplier<T> action) {
        switchLock.readLock().lock();
        try {
            return action.get();
        } finally {
            switchLock.readLock().unlock();
        }
    }

    /**
     * 持切换屏障读锁执行可抛受检异常的动作（带 loader 的读取路径使用）。
     * 与 {@link #runWrite(Supplier)} 同为读锁，读之间完全并行，仅切换临界区（写锁）短暂互斥；
     * 受检异常（如 Guava 的 {@link java.util.concurrent.ExecutionException}）原样透传，不做包装。
     */
    protected <T, E extends Exception> T runWriteChecked(CheckedSupplier<T, E> action) throws E {
        switchLock.readLock().lock();
        try {
            return action.get();
        } finally {
            switchLock.readLock().unlock();
        }
    }

    /**
     * 可抛受检异常的供给函数
     */
    @FunctionalInterface
    public interface CheckedSupplier<T, E extends Exception> {
        T get() throws E;
    }

    /**
     * 持切换写锁执行一段同步动作：与所有业务写（runWrite 读锁）互斥。
     * 供 REALTIME_CONSISTENT 在「拷贝存量 + 首次回放」阶段使用，
     * 该阶段没有在途业务写，消除并发乱序；窗口等待不得放进此临界区，
     * 否则整个预热期业务写被冻结。
     */
    public void runExclusive(Runnable action) {
        switchLock.writeLock().lock();
        try {
            action.run();
        } finally {
            switchLock.writeLock().unlock();
        }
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
                //视图写操作必须走双写镜像，否则热替换窗口内新实例丢数据
                return MirroredViews.keySet(delegate.keySet(),
                        key -> runWrite(() -> {
                            if (sync) {
                                mirrorInvalidate(key);
                            }
                        }),
                        () -> runWrite(() -> {
                            if (sync) {
                                mirrorInvalidateAll();
                            }
                        }));
            }

            @Override
            public Collection<Object> values() {
                return MirroredViews.values(delegate.values(), delegate.entrySet(),
                        key -> runWrite(() -> {
                            if (sync) {
                                mirrorInvalidate(key);
                            }
                        }),
                        () -> runWrite(() -> {
                            if (sync) {
                                mirrorInvalidateAll();
                            }
                        }));
            }

            @Override
            public Set<Entry<Object, Object>> entrySet() {
                return MirroredViews.entrySet(delegate.entrySet(),
                        key -> runWrite(() -> {
                            if (sync) {
                                mirrorInvalidate(key);
                            }
                        }),
                        (key, value) -> runWrite(() -> {
                            if (sync) {
                                mirrorPut(key, value);
                            }
                        }),
                        () -> runWrite(() -> {
                            if (sync) {
                                mirrorInvalidateAll();
                            }
                        }));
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
