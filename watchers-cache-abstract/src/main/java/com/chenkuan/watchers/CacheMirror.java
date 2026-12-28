package com.chenkuan.watchers;

import java.util.Map;

/**
 * 双写镜像契约：代理在业务写之后回调这些钩子，把写操作同步到新实例。
 * <p>
 * 同步流程的编排不在本接口：由实现层按生效模式取同步模板执行
 * （{@code SyncTemplateFactory.get(mode).execute(mirror)}），
 * 镜像自身只负责提供原子操作，不夹带流程逻辑。
 *
 * @author chenkuan
 */
public interface CacheMirror<K, V> {

    void afterPut(K key, V value);

    void afterPutAll(Map<? extends K, ? extends V> map);

    void afterInvalidate(K key);

    void afterInvalidateAll(Iterable<? extends K> keys);

    void afterInvalidateAll();
}
