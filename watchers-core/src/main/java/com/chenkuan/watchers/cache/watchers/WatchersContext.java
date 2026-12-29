package com.chenkuan.watchers.cache.watchers;

/**
 * watchers 运行期配置的唯一维护点（实例级，随容器装配）。
 * <p>
 * 由自动配置按「注解缺省值 + 用户 {@link WatchersConfig} 覆盖」合并后构造，
 * 切面在客户端方法入口直接读取这里，不再逐方法传参或解析注解属性。
 *
 * @author chenkuan
 */
public class WatchersContext {

    private final boolean cacheEnable;

    private final boolean dashboardEnable;

    private final boolean itselfEnable;

    public WatchersContext(boolean cacheEnable, boolean dashboardEnable, boolean itselfEnable) {
        this.cacheEnable = cacheEnable;
        this.dashboardEnable = dashboardEnable;
        this.itselfEnable = itselfEnable;
    }

    public boolean isCacheEnable() {
        return cacheEnable;
    }

    public boolean isDashboardEnable() {
        return dashboardEnable;
    }

    public boolean isItselfEnable() {
        return itselfEnable;
    }

    /**
     * 合并注解缺省值与用户配置：{@link WatchersConfig} 中非空字段覆盖注解值，
     * 未提供字段（或整个 Bean 缺席）保持注解值。
     */
    public static WatchersContext merge(boolean cacheEnable,
                                        boolean dashboardEnable,
                                        boolean itselfEnable,
                                        WatchersConfig config) {
        boolean cache = cacheEnable;
        boolean dashboard = dashboardEnable;
        boolean itself = itselfEnable;
        if (config != null) {
            if (config.getWatchersCacheClientEnable() != null) {
                cache = config.getWatchersCacheClientEnable();
            }
            if (config.getWatchersDashboardClientEnable() != null) {
                dashboard = config.getWatchersDashboardClientEnable();
            }
            if (config.getWatchersItselfClientEnable() != null) {
                itself = config.getWatchersItselfClientEnable();
            }
        }
        return new WatchersContext(cache, dashboard, itself);
    }
}
