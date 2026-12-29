package com.chenkuan.watchers.api;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheEntrySnapshot;
import com.chenkuan.watchers.CacheSnapshot;
import com.chenkuan.watchers.CacheStatsSnapshot;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 访问缓存状态、配置等只读查询操作。
 * <p>
 * 全部方法只读，不改变缓存数据与纳管状态；未启用时返回空数据
 * （{@code null}、空集合、{@code 0}、{@code false}），不抛异常。
 *
 * @author kuan
 */
public interface WatchersDashboardClient extends WatchersDashboardClientEnable {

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

    /**
     * 读取缓存内容快照（key / value / 剩余过期时间）。
     * <p>
     * 提供这个能力是为了让使用方能通过 watchers 观察缓存内容，而不必直接持有底层
     * 缓存实例 —— 直接用 {@code cache.asMap()} 会让使用方与 Caffeine / Guava 耦合，
     * 也无法在热替换后保证看到的是当前实例。
     * <p>
     * <b>注意</b>：读取只做遍历，不写入、不改变任何条目，也不会累加命中/未命中统计。
     * <p>
     * <b>上限</b>：单次最多返回 {@code 10_000} 条（硬上限），{@code limit} 为 {@code null}、
     * 非正数或超过硬上限时一律按硬上限处理。返回的是真实 key/value 快照，
     * <b>面向进程内可信调用方</b>；暴露给管理平台必须经 center 做鉴权、分页与审计。
     *
     * @param cacheName 缓存名
     * @param limit     最多返回多少条；{@code null} 或非正数按硬上限处理
     * @return 条目快照列表；缓存不存在或未启用时返回空列表
     */
    List<CacheEntrySnapshot> listEntries(String cacheName, Integer limit);

    /**
     * 读取缓存内容快照，默认按硬上限截断（与 {@link #listEntries(String, Integer)} 传入 {@code null} 等价）。
     *
     * @param cacheName 缓存名
     * @return 条目快照列表；缓存不存在或未启用时返回空列表
     */
    List<CacheEntrySnapshot> listEntries(String cacheName);
}
