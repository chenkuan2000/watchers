package com.chenkuan.watchers.cache.config;

import com.chenkuan.watchers.cache.starter.EnableCacheWatchersRegistrar;
import com.chenkuan.watchers.cache.client.WatchersManager;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.CacheSyncService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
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
