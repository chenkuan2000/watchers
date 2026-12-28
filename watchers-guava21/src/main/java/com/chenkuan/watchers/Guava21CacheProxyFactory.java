package com.chenkuan.watchers;

import com.chenkuan.watchers.factory.CacheProxyFactory;
import com.google.common.cache.Cache;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

/**
 * Guava 21.x 代理工厂项：把原始 Guava 缓存包装成 {@link Guava21CacheProxy}。
 * <p>
 * Guava 21 没有独有的版本特征类：声明 23.x 的特征类 {@code FluentFuture}
 * 为「缺席特征类」（{@link #versionMarkerAbsentClass()}），运行时不存在才匹配。
 * 版本判定自洽，<b>不再依赖注册顺序</b>（注册顺序只影响同级候选中谁先被尝试）。
 *
 * @author chenkuan
 */
public class Guava21CacheProxyFactory implements CacheProxyFactory.ProxyCreator, InitializingBean, DisposableBean {

    /**
     * Guava 23.x 独有的版本特征类（21.x 没有）；作为本项的缺席特征类。
     * 用字面量而非引用 guava23 模块常量：本模块不依赖 guava23（编译期解耦）
     */
    public static final String ABSENT_MARKER = "com.google.common.util.concurrent.FluentFuture";

    @Override
    public void afterPropertiesSet() {
        register();
    }

    @Override
    public void destroy() {
        CacheProxyFactory.unregister(this);
    }

    /**
     * 注册到代理工厂。非 Spring 场景（如测试）可直接调用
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
    public String versionMarkerAbsentClass() {
        return ABSENT_MARKER;
    }

    @Override
    public AbstractCacheProxy create(Object cacheBean) {
        return new Guava21CacheProxy((Cache<?, ?>) cacheBean);
    }
}
