package com.chenkuan.watchers;


import com.chenkuan.watchers.watchers.GuavaWatchers;
import com.chenkuan.watchers.watchers.Watchers;
import com.chenkuan.watchers.factory.WatchersBuilderFactory;
import com.google.common.cache.Cache;
import org.springframework.beans.factory.InitializingBean;

/**
 * @author chenkuan
 */

public class Guava23WatchersBuilder implements GuavaWatchersBuilder, InitializingBean {

    @Override
    public void afterPropertiesSet() {
        WatchersBuilderFactory.register(Cache.class, this);
    }

    @Override
    public Watchers buildWatchers(String beanName, Object cacheBean, CacheConfig cacheConfig) {

        Cache<?, ?> cache = (Cache<?, ?>) cacheBean;

        if (cacheConfig == null) {
            cacheConfig = CacheConfig.builder()
                    .cacheName(beanName)
                    .initializeSize((int) Math.min(cache.size(), Integer.MAX_VALUE))
                    .build();
        }

        return new GuavaWatchers(beanName, cache, cacheConfig);
    }
}
