package com.chenkuan.watchers;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * watchers 对外客户端契约。
 * <p>
 * 使用方只需依赖 {@code watchers-api} 即可完成编译与编程，无需接触
 * {@code watchers-core} 及其传递的 Caffeine / Guava 适配模块。
 * 运行期由实现层注册一个 Bean 供注入。
 * <p>
 * <b>降级语义</b>：未添加 {@code @EnableCacheWatchers} 或配置
 * {@code watchers.enable=false} 时，实现仍然存在但处于降级态 ——
 * 查询类方法返回空数据（{@code null}、空集合、{@code 0}、{@code false}），
 * 调控类方法为空操作且不抛异常。因此调用方可以无条件注入，不会因开关关闭而启动失败。
 *
 * @author chenkuan
 */
public interface WatchersClient {

    // ==================== 监控查询 ====================

    /**
     * 获取单个缓存的监控快照；不存在或未启用时返回 {@code null}。
     */
    CacheSnapshot getSnapshot(String cacheName);

    /**
     * 获取全部缓存的监控快照；未启用时返回空列表。
     */
    List<CacheSnapshot> listSnapshots();

    /**
     * 获取单个缓存的配置；不存在或未启用时返回 {@code null}。
     */
    CacheConfig getConfig(String cacheName);

    /**
     * 获取全部缓存的配置；未启用时返回空列表。
     */
    List<CacheConfig> listConfigs();

    /**
     * 获取单个缓存的条目数；不存在或未启用时返回 {@code null}。
     */
    Long getSize(String cacheName);

    /**
     * 获取全部缓存的条目数，key 为缓存名；未启用时返回空 Map。
     */
    Map<String, Long> getSizes();

    /**
     * 获取单个缓存的统计；缓存未开启 {@code recordStats} 或未启用时返回 {@code null}。
     */
    CacheStatsSnapshot getStats(String cacheName);

    /**
     * 获取全部缓存的统计，key 为缓存名；未启用时返回空 Map。
     */
    Map<String, CacheStatsSnapshot> getStats();

    /**
     * 获取缓存实现类型：{@code caffeine} / {@code guava} / {@code unknown}。
     */
    String getCacheKind(String cacheName);

    /**
     * 列出全部已纳管的缓存名；未启用时返回空集合。
     */
    Set<String> listCacheNames();

    /**
     * 已纳管的缓存数量。
     */
    int count();

    /**
     * 指定缓存是否已被纳管；未启用时返回 {@code false}。
     */
    boolean existsWatchers(String cacheName);

    // ==================== 热替换 ====================

    /**
     * 以快照模式异步热替换缓存实例，使用默认同步窗口。
     *
     * @return 任务信息；未启用时返回 {@code null}
     */
    SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig, CacheSyncMode mode);

    /**
     * 异步热替换缓存实例。
     *
     * @param syncWindow 增量/双写窗口期，{@link Duration#ZERO} 表示不等窗口直接切换
     * @return 任务信息；未启用时返回 {@code null}
     */
    SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig,
                              CacheSyncMode mode, Duration syncWindow);

    // ==================== 失效与清理 ====================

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

    // ==================== 注销 ====================

    /**
     * 移除指定缓存的监控。仅停止纳管，不影响缓存本身的数据与功能。
     */
    void removeWatchers(String cacheName);

    /**
     * 移除全部缓存的监控。
     */
    void removeAllWatchers();
}