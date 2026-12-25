package com.chenkuan.watchers.api;

/**
 * watchers 对外客户端契约：三个职责接口的聚合。
 * <ul>
 *   <li>{@link WatchersDashboardClient}：状态、配置、统计、内容等只读查询</li>
 *   <li>{@link WatchersCacheClient}：直接操作缓存数据（失效、清空、清理过期）</li>
 *   <li>{@link WatchersItselfClient}：操作 watchers 自身的能力（热替换、移除纳管、任务查询）</li>
 * </ul>
 * 只用到部分能力时，建议按职责注入对应的子接口，而不是整个 {@code WatchersClient}。
 *
 * @author kuan
 */
public interface WatchersClient extends WatchersCacheClient, WatchersDashboardClient, WatchersItselfClient {
}
