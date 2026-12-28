package com.chenkuan.watchers;

import com.chenkuan.watchers.factory.CacheProxyFactory;
import com.google.common.cache.Cache;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

/**
 * Guava 23.x 代理工厂项：把原始 Guava 缓存包装成 {@link Guava23CacheProxy}。
 * <p>
 * 版本特征类 {@code com.google.common.util.concurrent.FluentFuture} 为 23.x 独有（21.x 没有），
 * 运行时存在才注册生效；{@code WatchAspect} 只查 {@link CacheProxyFactory}，
 * 不编译期依赖本模块。
 *
 * @author chenkuan
 */
public class Guava23CacheProxyFactory implements CacheProxyFactory.ProxyCreator, InitializingBean, DisposableBean {

    /**
     * Guava 23.x 独有的版本特征类
     */
    public static final String VERSION_MARKER = "com.google.common.util.concurrent.FluentFuture";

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
        return new Guava23CacheProxy((Cache<?, ?>) cacheBean);
    }
}
