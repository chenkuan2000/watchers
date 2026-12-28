package com.chenkuan.watchers;

import com.chenkuan.watchers.builder.CacheExampleBuilder;
import com.chenkuan.watchers.factory.CacheExampleBuilderFactory;
import com.google.common.cache.CacheBuilder;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

import java.util.concurrent.TimeUnit;

/**
 * Guava 缓存实例构建器。21.x 与 23.x 的 CacheBuilder 公开 API 二进制一致，
 * 一份实现服务两个版本；按 key TTL 能力沿用接口默认回退（Guava 不迁移 TTL）。
 *
 * @author chenkuan
 **/
public class GuavaCacheBuilder implements CacheExampleBuilder, InitializingBean, DisposableBean {

    @Override
    public void afterPropertiesSet() {
        register();
    }

    @Override
    public void destroy() {
        unregister();
    }

    @Override
    public void register() {
        CacheExampleBuilderFactory.register(AbstractGuavaCacheProxy.class, this);
    }

    @Override
    public void unregister() {
        CacheExampleBuilderFactory.unregister(AbstractGuavaCacheProxy.class, this);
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
        //统计跟随配置：未指定默认开启（监控需要）；显式 false 则不开
        if (!Boolean.FALSE.equals(cacheConfig.getRecordStats())) {
            builder.recordStats();
        }
        return builder.build();
    }

}
