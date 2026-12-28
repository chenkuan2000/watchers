package com.chenkuan.watchers;

import java.util.AbstractCollection;
import java.util.AbstractSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Map 视图的双写包装：keySet / values / entrySet 的写操作
 * （remove、iterator.remove、Entry.setValue、clear、removeIf、retainAll）
 * 全部路由回代理的镜像钩子，读操作直通底层视图。
 * <p>
 * 为什么需要：代理的 asMap 只包了 Map 本身的写方法，三个集合视图若直接透传，
 * 业务经 {@code asMap().keySet().remove(k)} 等路径写入/删除时会绕过双写，
 * 热替换窗口期内新实例丢数据。
 * <p>
 * values 视图的删除（remove(value)、iterator.remove）按「首个匹配值的 key」
 * 定位后镜像 invalidate，与 ConcurrentMap.values().remove 只删一个匹配项的语义一致。
 * <p>
 * 所有写回调都在代理的 runWrite 临界区内执行（由 asMapView 传入的钩子保证），
 * 与直接写 Map 的屏障语义一致。
 *
 * @author chenkuan
 */
final class MirroredViews {

    private MirroredViews() {
    }

    /**
     * keySet 视图：删除类操作镜像 invalidate，读直通
     */
    static Set<Object> keySet(Set<Object> delegate,
                              Consumer<Object> removeHook,
                              Runnable clearHook) {
        return new AbstractSet<Object>() {
            @Override
            public Iterator<Object> iterator() {
                return new MirroredKeyIterator(delegate.iterator(), removeHook);
            }

            @Override
            public int size() {
                return delegate.size();
            }

            @Override
            public boolean contains(Object o) {
                return delegate.contains(o);
            }

            @Override
            public boolean remove(Object o) {
                boolean removed = delegate.remove(o);
                if (removed) {
                    removeHook.accept(o);
                }
                return removed;
            }

            @Override
            public void clear() {
                delegate.clear();
                clearHook.run();
            }

            @Override
            public boolean removeIf(Predicate<? super Object> filter) {
                //逐 key 镜像，保证每个被删的 key 都同步到新实例
                boolean changed = false;
                Iterator<Object> it = iterator();
                while (it.hasNext()) {
                    if (filter.test(it.next())) {
                        it.remove();
                        changed = true;
                    }
                }
                return changed;
            }

            @Override
            public boolean retainAll(Collection<?> c) {
                boolean changed = false;
                Iterator<Object> it = iterator();
                while (it.hasNext()) {
                    if (!c.contains(it.next())) {
                        it.remove();
                        changed = true;
                    }
                }
                return changed;
            }
        };
    }

    /**
     * values 视图：删除按「首个匹配值的 key」镜像 invalidate。
     * entrySource 与 values 同源（同一个底层 Map），用于按值定位 key
     */
    static Collection<Object> values(Collection<Object> delegate,
                                     Set<Map.Entry<Object, Object>> entrySource,
                                     Consumer<Object> removeKeyHook,
                                     Runnable clearHook) {
        return new AbstractCollection<Object>() {
            @Override
            public Iterator<Object> iterator() {
                Iterator<Map.Entry<Object, Object>> it = entrySource.iterator();
                return new Iterator<Object>() {
                    private Object lastKey;
                    private boolean hasLast;

                    @Override
                    public boolean hasNext() {
                        return it.hasNext();
                    }

                    @Override
                    public Object next() {
                        Map.Entry<Object, Object> entry = it.next();
                        lastKey = entry.getKey();
                        hasLast = true;
                        return entry.getValue();
                    }

                    @Override
                    public void remove() {
                        it.remove();
                        if (hasLast) {
                            removeKeyHook.accept(lastKey);
                            hasLast = false;
                        }
                    }
                };
            }

            @Override
            public int size() {
                return delegate.size();
            }

            @Override
            public boolean contains(Object o) {
                return delegate.contains(o);
            }

            @Override
            public boolean remove(Object o) {
                //先定位首个匹配值的 key，再委托删除，保证镜像 key 与真实删除一致
                Object key = null;
                for (Map.Entry<Object, Object> entry : entrySource) {
                    if (Objects.equals(entry.getValue(), o)) {
                        key = entry.getKey();
                        break;
                    }
                }
                boolean removed = delegate.remove(o);
                if (removed && key != null) {
                    removeKeyHook.accept(key);
                }
                return removed;
            }

            @Override
            public void clear() {
                delegate.clear();
                clearHook.run();
            }

            @Override
            public boolean removeIf(Predicate<? super Object> filter) {
                boolean changed = false;
                Iterator<Object> it = iterator();
                while (it.hasNext()) {
                    if (filter.test(it.next())) {
                        it.remove();
                        changed = true;
                    }
                }
                return changed;
            }

            @Override
            public boolean retainAll(Collection<?> c) {
                boolean changed = false;
                Iterator<Object> it = iterator();
                while (it.hasNext()) {
                    if (!c.contains(it.next())) {
                        it.remove();
                        changed = true;
                    }
                }
                return changed;
            }
        };
    }

    /**
     * entrySet 视图：iterator.remove 与 Entry.setValue 镜像，读直通
     */
    static Set<Map.Entry<Object, Object>> entrySet(Set<Map.Entry<Object, Object>> delegate,
                                                   Consumer<Object> removeHook,
                                                   BiConsumer<Object, Object> putHook,
                                                   Runnable clearHook) {
        return new AbstractSet<Map.Entry<Object, Object>>() {
            @Override
            public Iterator<Map.Entry<Object, Object>> iterator() {
                Iterator<Map.Entry<Object, Object>> it = delegate.iterator();
                return new Iterator<Map.Entry<Object, Object>>() {
                    private Object lastKey;
                    private boolean hasLast;

                    @Override
                    public boolean hasNext() {
                        return it.hasNext();
                    }

                    @Override
                    public Map.Entry<Object, Object> next() {
                        Map.Entry<Object, Object> entry = it.next();
                        lastKey = entry.getKey();
                        hasLast = true;
                        return new MirroredEntry(entry, putHook);
                    }

                    @Override
                    public void remove() {
                        it.remove();
                        if (hasLast) {
                            removeHook.accept(lastKey);
                            hasLast = false;
                        }
                    }
                };
            }

            @Override
            public int size() {
                return delegate.size();
            }

            @Override
            public boolean contains(Object o) {
                return delegate.contains(o);
            }

            @Override
            public boolean remove(Object o) {
                if (!(o instanceof Map.Entry)) {
                    return false;
                }
                Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
                boolean removed = delegate.remove(o);
                if (removed) {
                    removeHook.accept(entry.getKey());
                }
                return removed;
            }

            @Override
            public void clear() {
                delegate.clear();
                clearHook.run();
            }

            @Override
            public boolean removeIf(Predicate<? super Map.Entry<Object, Object>> filter) {
                boolean changed = false;
                Iterator<Map.Entry<Object, Object>> it = iterator();
                while (it.hasNext()) {
                    if (filter.test(it.next())) {
                        it.remove();
                        changed = true;
                    }
                }
                return changed;
            }

            @Override
            public boolean retainAll(Collection<?> c) {
                boolean changed = false;
                Iterator<Map.Entry<Object, Object>> it = iterator();
                while (it.hasNext()) {
                    if (!c.contains(it.next())) {
                        it.remove();
                        changed = true;
                    }
                }
                return changed;
            }
        };
    }

    /**
     * key 迭代器：remove 后镜像 invalidate
     */
    private static final class MirroredKeyIterator implements Iterator<Object> {
        private final Iterator<Object> delegate;
        private final Consumer<Object> removeHook;
        private Object last;
        private boolean hasLast;

        private MirroredKeyIterator(Iterator<Object> delegate, Consumer<Object> removeHook) {
            this.delegate = delegate;
            this.removeHook = removeHook;
        }

        @Override
        public boolean hasNext() {
            return delegate.hasNext();
        }

        @Override
        public Object next() {
            last = delegate.next();
            hasLast = true;
            return last;
        }

        @Override
        public void remove() {
            delegate.remove();
            if (hasLast) {
                removeHook.accept(last);
                hasLast = false;
            }
        }
    }

    /**
     * Entry 包装：setValue 走镜像 put，getKey/getValue 直通
     */
    private static final class MirroredEntry implements Map.Entry<Object, Object> {
        private final Map.Entry<Object, Object> delegate;
        private final BiConsumer<Object, Object> putHook;

        private MirroredEntry(Map.Entry<Object, Object> delegate, BiConsumer<Object, Object> putHook) {
            this.delegate = delegate;
            this.putHook = putHook;
        }

        @Override
        public Object getKey() {
            return delegate.getKey();
        }

        @Override
        public Object getValue() {
            return delegate.getValue();
        }

        @Override
        public Object setValue(Object value) {
            Objects.requireNonNull(value, "value must not be null");
            Object prev = delegate.setValue(value);
            putHook.accept(delegate.getKey(), value);
            return prev;
        }

        @Override
        public boolean equals(Object o) {
            return delegate.equals(o);
        }

        @Override
        public int hashCode() {
            return delegate.hashCode();
        }
    }
}
