package com.chenkuan.watchers.api;

import java.util.Map;
import java.util.Set;

/**
 * 直接访问缓存实例的操作：写入、失效、清理、读取 key。
 * <p>
 * 这些方法作用于缓存内的数据，不改变纳管状态与缓存配置；
 * 未启用或缓存不存在时写操作为空操作、查询返回空集合，不抛异常。
 *
 * @author kuan
 */
public interface WatchersCacheClient extends WatchersCacheClientEnable {

    /**
     * 写入单个条目；key 已存在时覆盖。
     * <p>
     * 写入走 watchers 代理：热替换的双写窗口期内会同步到新实例。
     * 未启用或缓存不存在时为空操作。
     */
    void add(String cacheName, Object key, Object value);

    /**
     * 批量写入条目；已存在的 key 覆盖。
     * <p>
     * 写入走 watchers 代理：热替换的双写窗口期内会同步到新实例。
     * 未启用或缓存不存在时为空操作。
     */
    void addAll(String cacheName, Map<?, ?> entries);

    /**
     * 获取缓存当前的全部 key（瞬时快照），全量返回、不分页。
     * <p>
     * 只读遍历，不累加命中/未命中统计。
     *
     * @return key 集合；缓存不存在或未启用时返回空集合
     */
    Set<Object> listKeys(String cacheName);

    /**
     * 按 key 失效；未启用或缓存不存在时为空操作。
     */
    void invalidate(String cacheName, Object key);

    /**
     * 按 key 批量失效；未启用或缓存不存在时为空操作。
     */
    void invalidateAll(String cacheName, Iterable<?> keys);

    /**
     * 清空指定缓存；未启用或缓存不存在时为空操作。
     */
    void clearCache(String cacheName);

    /**
     * 清空全部已纳管缓存；未启用时为空操作。
     */
    void clearAll();

    /**
     * 清理指定缓存的过期条目（Caffeine 为惰性淘汰，需显式触发）。
     */
    void cleanUp(String cacheName);

    /**
     * 清理全部已纳管缓存的过期条目。
     */
    void cleanUpAll();
}
