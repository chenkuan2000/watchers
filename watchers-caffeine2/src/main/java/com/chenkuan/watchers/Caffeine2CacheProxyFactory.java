package com.chenkuan.watchers;

import com.chenkuan.watchers.factory.CacheProxyFactory;
import com.github.benmanes.caffeine.cache.Cache;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

/**
 * Caffeine 2.x 代理工厂项：把原始 Caffeine 缓存包装成 {@link Caffeine2CacheProxy}。
 * <p>
 * 版本特征类 {@code com.github.benmanes.caffeine.base.UnsafeAccess} 为 2.x 独有，
 * 运行时存在才注册生效；{@code WatchAspect} 只查 {@link CacheProxyFactory}，
 * 不编译期依赖本模块。
 *
 * @author chenkuan
 */
public class Caffeine2CacheProxyFactory implements CacheProxyFactory.ProxyCreator, InitializingBean, DisposableBean {

    /**
     * Caffeine 2.x 独有的版本特征类
     */
    public static final String VERSION_MARKER = "com.github.benmanes.caffeine.base.UnsafeAccess";

    @Override
    public void afterPropertiesSet() {
        register();
    }

    /**
     * 注册到代理工厂。非 Spring 场景（如测试）可直接调用
     */
    public void register() {
        CacheProxyFactory.register(this);
    }

    @Override
    public void destroy() {
        CacheProxyFactory.unregister(this);
    }

    @Override
    public Class<?> cacheType() {
        return Cache.class;
    }

    @Override
    public String versionMarkerClass() {
        return VERSION_MARKER;
    }

    @Override
    public AbstractCacheProxy create(Object cacheBean) {
        return new Caffeine2CacheProxy((Cache<?, ?>) cacheBean);
    }
}
