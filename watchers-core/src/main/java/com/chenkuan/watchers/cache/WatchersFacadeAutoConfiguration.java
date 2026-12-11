package com.chenkuan.watchers.cache;

import com.chenkuan.watchers.cache.client.WatchersManager;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.CacheSyncService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * {@link WatchersManager} 门面装配。
 * <p>
 * 与 {@link ComponentAutoConfiguration} 分开的原因：门面必须<b>始终存在</b>。
 * 使用方通常会把 {@code WatchersManager} 直接注入到自己的服务里，
 * 如果它随开关一起消失，{@code watchers.enable=false} 这个「线上应急开关」就会把应用启动搞挂，
 * 反而比不关更危险。
 * <p>
 * 因此这里分两条路：
 * <ul>
 *     <li>已启用：装配真实实现，正常读写缓存监控数据；</li>
 *     <li>未启用（无注解或 {@code watchers.enable=false}）：装配降级态实例，
 *         查询返回空数据、调控抛异常，不注册切面、不创建线程池、不产生任何副作用。</li>
 * </ul>
 *
 * @author chenkuan
 */
@Configuration
public class WatchersFacadeAutoConfiguration {

    /**
     * 已启用：真实门面。
     */
    @Bean("watchersManager")
    @ConditionalOnProperty(name = EnableCacheWatchersRegistrar.ENABLED_PROPERTY, havingValue = "true")
    public WatchersManager watchersManager(WatchersRegistrar watchersRegistrar,
                                           CacheSyncService cacheSyncService) {
        return new WatchersManager(watchersRegistrar, cacheSyncService);
    }

    /**
     * 未启用：降级门面。属性缺失（未加注解）或显式非 true 时生效。
     */
    @Bean("watchersManager")
    @ConditionalOnProperty(name = EnableCacheWatchersRegistrar.ENABLED_PROPERTY,
            havingValue = "false", matchIfMissing = true)
    public WatchersManager disabledWatchersManager() {
        return WatchersManager.disabled();
    }
}