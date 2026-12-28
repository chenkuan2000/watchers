package com.chenkuan.watchers;


import com.chenkuan.watchers.watchers.GuavaWatchers;
import com.chenkuan.watchers.watchers.Watchers;
import com.chenkuan.watchers.factory.WatchersBuilderFactory;
import com.google.common.cache.Cache;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

/**
 * @author chenkuan
 */

public class Guava23WatchersBuilder implements GuavaWatchersBuilder, InitializingBean, DisposableBean {

    @Override
    public void afterPropertiesSet() {
        WatchersBuilderFactory.register(Cache.class, this);
    }

    @Override
    public void unregister() {
        WatchersBuilderFactory.unregister(Cache.class, this);
    }

    @Override
    public void destroy() {
        unregister();
    }

    @Override
    public Watchers buildWatchers(String beanName, Object cacheBean, CacheConfig cacheConfig) {

        Cache<?, ?> cache = (Cache<?, ?>) cacheBean;

        //缓存类型与版本由本 builder 在编译期确定，直接填充；已有配置也强制覆盖
        cacheConfig = cacheConfig == null
                ? CacheConfig.builder()
                        .cacheName(beanName)
                        .initializeSize((int) Math.min(cache.size(), Integer.MAX_VALUE))
                        .cacheType("guava")
                        .cacheVersion(23)
                        .build()
                : cacheConfig.copy();
        cacheConfig.setCacheType("guava");
        cacheConfig.setCacheVersion(23);

        return new GuavaWatchers(beanName, cache, cacheConfig);
    }
}
