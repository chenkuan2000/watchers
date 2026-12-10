package com.chenkuan.watchers;


import com.chenkuan.watchers.watchers.CaffeineWatchers;
import com.chenkuan.watchers.watchers.Watchers;
import com.chenkuan.watchers.factory.WatchersBuilderFactory;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Policy;
import org.springframework.beans.factory.InitializingBean;

import java.time.Duration;
import java.util.concurrent.TimeUnit;


/**
 * @author chenkuan
 */

public class Caffeine2WatchersBuilder implements CaffeineWatchersBuilder, InitializingBean {

    @Override
    public void afterPropertiesSet() {
        WatchersBuilderFactory.register(Cache.class, this);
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

        if (cacheConfig == null) {
            cacheConfig = CacheConfig.builder()
                    .cacheName(beanName)
                    .initializeSize(initializeSize)
                    .maxSize(maxSize)
                    .expireAfterAccess(expireAfterAccess)
                    .expireAfterWrite(expireAfterWrite)
                    .timeUnit(TimeUnit.NANOSECONDS)
                    .expireVariably(expireVariably)
                    .build();
        }

        return new CaffeineWatchers(beanName, cache, cacheConfig);
    }
}
