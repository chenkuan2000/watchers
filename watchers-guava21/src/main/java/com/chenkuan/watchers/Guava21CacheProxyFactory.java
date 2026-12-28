package com.chenkuan.watchers;

import com.chenkuan.watchers.factory.CacheProxyFactory;
import com.google.common.cache.Cache;
import org.springframework.beans.factory.InitializingBean;

/**
 * Guava 21.x 代理工厂项：把原始 Guava 缓存包装成 {@link Guava21CacheProxy}。
 * <p>
 * Guava 21 没有独有的版本特征类，用「23.x 特征类不存在」判否：
 * 本工厂项声明 {@link #versionMarkerClass()} 为 null（不做存在性判断），
 * 注册顺序上 23.x 工厂项在前（见 starter 自动配置），23.x 存在时先命中 23.x，
 * 否则落到本工厂项。
 *
 * @author chenkuan
 */
public class Guava21CacheProxyFactory implements CacheProxyFactory.ProxyCreator, InitializingBean {

    @Override
    public void afterPropertiesSet() {
        register();
    }

    /**
     * 注册到代理工厂。非 Spring 场景（如测试）可直接调用。
     * 注意：本项不做版本判否，必须在 23.x 工厂项之后注册（见 starter 自动配置）
     */
    public void register() {
        CacheProxyFactory.register(this);
    }

    @Override
    public Class<?> cacheType() {
        return Cache.class;
    }

    @Override
    public String versionMarkerClass() {
        return null;
    }

    @Override
    public AbstractCacheProxy create(Object cacheBean) {
        return new Guava21CacheProxy((Cache<?, ?>) cacheBean);
    }
}
