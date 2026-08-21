package com.chenkuan.watchers.cache.watchers;


import com.chenkuan.watchers.CacheConfig;


import com.chenkuan.watchers.builder.CacheExampleBuilder;
import com.chenkuan.watchers.builder.WatchersBuilder;
import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.watchers.Watchers;
import com.chenkuan.watchers.factory.CacheExampleBuilderFactory;
import com.chenkuan.watchers.factory.WatchersBuilderFactory;
import com.chenkuan.watchers.factory.WatchersFactory;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

import java.util.Map;

/**
 * @author chenkuan
 */

public class WatchersRegistrar implements ApplicationContextAware {

    private ApplicationContext applicationContext;

    @Override
    public void setApplicationContext(@NotNull ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }

    public static void createWatchers(String beanName, Object cacheBean, Class<?> clazz) {

        createWatchers(beanName, cacheBean, null, clazz);

    }

    private static void createWatchers(String beanName, Object cacheBean, CacheConfig cacheConfig, Class<?> clazz) {
        WatchersBuilder watchersBuilder = (WatchersBuilder) WatchersBuilderFactory.get(clazz);

        if (watchersBuilder == null) {
            return;
        }

        Watchers watchers = watchersBuilder.buildWatchers(beanName, cacheBean, cacheConfig);
        WatchersFactory.registerCacheWatchers(beanName, watchers);
    }

    private Object createCacheExample(Class<?> clazz, CacheConfig cacheConfig) {
        CacheExampleBuilder cacheExampleBuilder = (CacheExampleBuilder) CacheExampleBuilderFactory.get(clazz);
        if (cacheExampleBuilder == null) {
            throw new IllegalStateException("no CacheExampleBuilder for type: " + clazz);
        }
        return cacheExampleBuilder.buildCache(cacheConfig);
    }

    public void replaceCache(String cacheName, CacheConfig cacheConfig) {

        DefaultListableBeanFactory beanFactory = (DefaultListableBeanFactory) applicationContext.getAutowireCapableBeanFactory();
        if (!beanFactory.containsBean(cacheName)) {
            throw new IllegalArgumentException("cache bean not found: " + cacheName);
        }

        Class<?> clazz = applicationContext.getType(cacheName);
        Object bean = beanFactory.getBean(cacheName);
        if (!(bean instanceof AbstractCacheProxy)) {
            throw new IllegalStateException("cache bean is not a watchers proxy: " + cacheName);
        }

        if (existsWatchers(cacheName)) {
            removeWatchers(cacheName);
        }

        Object cache = createCacheExample(clazz, cacheConfig);
        createWatchers(cacheName, cache, cacheConfig, clazz);

        AbstractCacheProxy cacheProxy = (AbstractCacheProxy) bean;
        cacheProxy.replaceCache(cache);
    }

    /**
     * 清空缓存全部条目
     */
    public void clearCache(String cacheName) {
        DefaultListableBeanFactory beanFactory = (DefaultListableBeanFactory) applicationContext.getAutowireCapableBeanFactory();
        if (!beanFactory.containsBean(cacheName)) {
            throw new IllegalArgumentException("cache bean not found: " + cacheName);
        }

        Object bean = beanFactory.getBean(cacheName);
        if (invokeInvalidateAll(bean)) {
            return;
        }
        throw new IllegalStateException("unsupported cache type, cannot clear: " + cacheName);
    }

    private boolean invokeInvalidateAll(Object bean) {
        try {
            bean.getClass().getMethod("invalidateAll").invoke(bean);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("failed to clear cache", e);
        }
    }


    /**
     * 移除CacheWatchers
     */
    public void removeWatchers(String cacheName) {
        WatchersFactory.removeCacheWatchers(cacheName);
    }


    /**
     * 获取CacheWatchers
     */
    public Map<String, Watchers> getWatchers() {
        return WatchersFactory.getCacheWatchers();
    }


    /**
     * 获取CacheWatchers
     */
    public Watchers getWatchers(String cacheName) {
        return WatchersFactory.getCacheWatchers(cacheName);
    }

    /**
     * 判断CacheWatchers是否存在
     */
    public boolean existsWatchers(String cacheName) {
        return WatchersFactory.getCacheWatchers(cacheName) != null;
    }


}
