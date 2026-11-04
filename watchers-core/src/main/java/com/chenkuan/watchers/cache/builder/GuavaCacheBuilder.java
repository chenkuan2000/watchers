package com.chenkuan.watchers.cache.builder;

import com.chenkuan.watchers.builder.CacheExampleBuilder;
import com.chenkuan.watchers.factory.CacheExampleBuilderFactory;
import com.chenkuan.watchers.AbstractGuavaCacheProxy;
import com.chenkuan.watchers.CacheConfig;
import com.google.common.cache.CacheBuilder;
import org.springframework.beans.factory.InitializingBean;

import java.util.concurrent.TimeUnit;

/**
 * @author chenkuan
 **/

public class GuavaCacheBuilder implements CacheExampleBuilder, InitializingBean {

    @Override
    public void afterPropertiesSet() {
        CacheExampleBuilderFactory.register(AbstractGuavaCacheProxy.class, this);
    }

    @Override
    public Object buildCache(CacheConfig cacheConfig) {
        CacheBuilder<Object, Object> builder = CacheBuilder.newBuilder();
        if (cacheConfig.getInitializeSize() != null) {
            builder.initialCapacity(cacheConfig.getInitializeSize());
        }
        if (cacheConfig.getMaxSize() != null) {
            builder.maximumSize(cacheConfig.getMaxSize());
        }
        if (cacheConfig.getExpireAfterAccess() != null) {
            builder.expireAfterAccess(cacheConfig.getExpireAfterAccess().toNanos(), TimeUnit.NANOSECONDS);
        }
        if (cacheConfig.getExpireAfterWrite() != null) {
            builder.expireAfterWrite(cacheConfig.getExpireAfterWrite().toNanos(), TimeUnit.NANOSECONDS);
        }
        return builder.recordStats().build();
    }

}
