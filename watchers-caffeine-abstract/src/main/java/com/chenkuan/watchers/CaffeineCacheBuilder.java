package com.chenkuan.watchers;

import com.chenkuan.watchers.builder.CacheExampleBuilder;
import com.chenkuan.watchers.factory.CacheExampleBuilderFactory;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;

/**
 * Caffeine 缓存实例构建器的公共骨架：容量、过期、统计等两版本一致的构建参数在此收口。
 * <p>
 * 按 key TTL 能力（保留 TTL 的同步模式使用）存在版本差异：
 * 3.x 可用自定义 Expiry 构建出 {@code Policy.VarExpiration}，2.x 不提供（设计决策），
 * 由版本子类覆写 {@link #buildCacheWithPerKeyTtl(CacheConfig)} 决定。
 * <p>
 * 本层编译期链接 2.x API，只使用两版本二进制签名一致的方法。
 *
 * @author chenkuan
 **/
public abstract class CaffeineCacheBuilder implements CacheExampleBuilder, InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(CaffeineCacheBuilder.class);

    @Override
    public void afterPropertiesSet() {
        register();
    }

    @Override
    public void register() {
        CacheExampleBuilderFactory.register(AbstractCaffeineCacheProxy.class, this);
    }

    @Override
    public Object buildCache(CacheConfig cacheConfig) {
        return doBuild(cacheConfig, false);
    }

    /**
     * 默认回退普通构建：无法提供按 key TTL 能力的版本（2.x）不迁移 TTL
     */
    @Override
    public Object buildCacheWithPerKeyTtl(CacheConfig cacheConfig) {
        return doBuild(cacheConfig, false);
    }

    /**
     * @param perKeyTtl true 时以自定义 Expiry 表达配置的写/访问过期，
     *                  使新实例获得按 key 设置剩余 TTL 的能力（仅 3.x 子类会传 true）
     */
    protected Object doBuild(CacheConfig cacheConfig, boolean perKeyTtl) {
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
            if (perKeyTtl) {
                //语义等价 expireAfterAccess：创建/更新/读取均重置为配置 TTL；
                //同时获得 Policy.VarExpiration 的按 key TTL 能力
                builder.expireAfter(CaffeineTtlExpiry.of(cacheConfig.getExpireAfterAccess(), true));
            } else {
                builder.expireAfterAccess(cacheConfig.getExpireAfterAccess());
            }
        }
        if (cacheConfig.getExpireAfterWrite() != null) {
            if (perKeyTtl) {
                //语义等价 expireAfterWrite：创建按 TTL、更新重置、读取不续期；
                //同时获得 Policy.VarExpiration 的按 key TTL 能力
                builder.expireAfter(CaffeineTtlExpiry.of(cacheConfig.getExpireAfterWrite(), false));
            } else {
                builder.expireAfterWrite(cacheConfig.getExpireAfterWrite());
            }
        }
        //统计跟随配置：未指定默认开启（监控需要）；显式 false 则不开，
        //热替换还原时由探测结果填入，保证与原缓存一致
        if (!Boolean.FALSE.equals(cacheConfig.getRecordStats())) {
            builder.recordStats();
        }
        return builder.build();
    }
}
