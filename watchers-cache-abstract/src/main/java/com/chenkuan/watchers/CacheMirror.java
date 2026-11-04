package com.chenkuan.watchers;

import java.util.Map;

/**
 * @author chenkuan
 */
public interface CacheMirror<K, V> {

    void afterPut(K key, V value);

    void afterPutAll(Map<? extends K, ? extends V> map);

    void afterInvalidate(K key);

    void afterInvalidateAll(Iterable<? extends K> keys);

    void afterInvalidateAll();

    void sync();
}
