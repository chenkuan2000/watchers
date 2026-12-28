package com.chenkuan.watchers;


import com.chenkuan.watchers.watchers.CaffeineWatchers;
import com.chenkuan.watchers.watchers.Watchers;
import com.chenkuan.watchers.factory.WatchersBuilderFactory;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Policy;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

import java.time.Duration;
import java.util.concurrent.TimeUnit;


/**
 * @author chenkuan
 */

public class Caffeine3WatchersBuilder implements CaffeineWatchersBuilder, InitializingBean, DisposableBean {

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

        Policy<?, ?> policy = cache.policy();

        long estimatedSize = cache.estimatedSize();
        Integer initializeSize = estimatedSize > Integer.MAX_VALUE
                ? Integer.MAX_VALUE
                : (int) estimatedSize;
        Long maxSize = policy.eviction().map(Policy.Eviction::getMaximum).orElse(null);
        Duration expireAfterAccess = policy.expireAfterAccess()
                .map(expiration -> Duration.ofNanos(expiration.getExpiresAfter(TimeUnit.NANOSECONDS)))
                .orElse(null);
        Duration expireAfterWrite = policy.expireAfterWrite()
                .map(expiration -> Duration.ofNanos(expiration.getExpiresAfter(TimeUnit.NANOSECONDS)))
                .orElse(null);
        Boolean expireVariably = cache.policy().expireVariably().isPresent();

        //缓存类型与版本由本 builder 在编译期确定，直接填充；已有配置也强制覆盖，
        //保证对外展示与热替换回路上的这两个字段永远来自真实原缓存
        cacheConfig = cacheConfig == null
                ? CacheConfig.builder()
                        .cacheName(beanName)
                        .initializeSize(initializeSize)
                        .maxSize(maxSize)
                        .expireAfterAccess(expireAfterAccess)
                        .expireAfterWrite(expireAfterWrite)
                        .timeUnit(TimeUnit.NANOSECONDS)
                        .expireVariably(expireVariably)
                        .cacheType("caffeine")
                        .cacheVersion(3)
                        .build()
                : cacheConfig.copy();
        cacheConfig.setCacheType("caffeine");
        cacheConfig.setCacheVersion(3);

        return new CaffeineWatchers(beanName, cache, cacheConfig);
    }
}
