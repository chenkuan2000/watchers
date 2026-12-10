package com.chenkuan.watchers.cache.builder;

import com.chenkuan.watchers.AbstractCaffeineCacheProxy;
import com.chenkuan.watchers.builder.CacheExampleBuilder;
import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.factory.CacheExampleBuilderFactory;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;

/**
 * @author chenkuan
 **/

public class CaffeineCacheBuilder implements CacheExampleBuilder, InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(CaffeineCacheBuilder.class);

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

        // expireVariably 依赖业务自定义 Expiry，无法从布尔标记完整还原；热替换时回退到固定 TTL
        if (Boolean.TRUE.equals(cacheConfig.getExpireVariably())) {
            log.warn("cache [{}] uses expireVariably; hot-replace cannot restore custom Expiry and will use fixed TTL if present",
                    cacheConfig.getCacheName());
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
