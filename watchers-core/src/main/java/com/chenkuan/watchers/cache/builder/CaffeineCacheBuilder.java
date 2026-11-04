package com.chenkuan.watchers.cache.builder;

import com.chenkuan.watchers.AbstractCaffeineCacheProxy;
import com.chenkuan.watchers.builder.CacheExampleBuilder;
import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.factory.CacheExampleBuilderFactory;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.InitializingBean;

/**
 * @author chenkuan
 **/

public class CaffeineCacheBuilder implements CacheExampleBuilder, InitializingBean {

    @Override
    public void afterPropertiesSet() {
        CacheExampleBuilderFactory.register(AbstractCaffeineCacheProxy.class, this);
    }

    @Override
    public Object buildCache(CacheConfig cacheConfig) {
        Caffeine<Object, Object> builder = Caffeine.newBuilder();
        if (cacheConfig.getInitializeSize() != null) {
            builder.initialCapacity(cacheConfig.getInitializeSize());
        }
        if (cacheConfig.getMaxSize() != null) {
            builder.maximumSize(cacheConfig.getMaxSize());
        }
        if (cacheConfig.getExpireAfterAccess() != null) {
            builder.expireAfterAccess(cacheConfig.getExpireAfterAccess());
        }
        if (cacheConfig.getExpireAfterWrite() != null) {
            builder.expireAfterWrite(cacheConfig.getExpireAfterWrite());
        }
        return builder.recordStats().build();
    }

}
