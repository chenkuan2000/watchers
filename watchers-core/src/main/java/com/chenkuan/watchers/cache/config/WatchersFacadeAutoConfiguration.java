package com.chenkuan.watchers.cache.config;

import com.chenkuan.watchers.WatchersClient;
import com.chenkuan.watchers.cache.client.DisabledWatchersClient;
import com.chenkuan.watchers.cache.client.WatchersManager;
import com.chenkuan.watchers.cache.starter.EnableCacheWatchersRegistrar;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.CacheSyncService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 注册 {@link WatchersClient} 门面，保证该 Bean <b>在任何情况下都存在于容器中</b>：
 * <ul>
 *     <li>已启用（{@code watchers.enable=true}）：注册真实实现 {@link WatchersManager}；</li>
 *     <li>未启用：注册降级实现 {@link DisabledWatchersClient}。</li>
 * </ul>
 * 这样使用方可以无条件 {@code @Autowired WatchersClient}，不会因为开关关闭而启动失败。
 *
 * @author chenkuan
 */
@Configuration
public class WatchersFacadeAutoConfiguration {

    /**
     * 已启用：真实门面。
     * <p>
     * 方法返回类型故意声明为 {@link WatchersClient} 而不是 {@link WatchersManager}，
     * 避免使用方按具体类型注入后无法切换降级实现。
     */
    @Bean("watchersManager")
    @ConditionalOnProperty(name = EnableCacheWatchersRegistrar.ENABLED_PROPERTY, havingValue = "true")
    public WatchersClient watchersManager(WatchersRegistrar watchersRegistrar,
                                          CacheSyncService cacheSyncService) {
        return new WatchersManager(watchersRegistrar, cacheSyncService);
    }

    /**
     * 未启用：降级门面。属性缺失（未加注解）或显式非 true 时生效。
     */
    @Bean("watchersManager")
    @ConditionalOnProperty(name = EnableCacheWatchersRegistrar.ENABLED_PROPERTY,
            havingValue = "false", matchIfMissing = true)
    public WatchersClient disabledWatchersManager() {
        return DisabledWatchersClient.INSTANCE;
    }
}