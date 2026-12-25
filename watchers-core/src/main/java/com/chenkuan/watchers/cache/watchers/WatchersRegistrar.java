package com.chenkuan.watchers.cache.watchers;


import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheStatsSnapshot;
import com.chenkuan.watchers.builder.CacheExampleBuilder;
import com.chenkuan.watchers.builder.WatchersBuilder;
import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.watchers.Watchers;
import com.chenkuan.watchers.factory.CacheExampleBuilderFactory;
import com.chenkuan.watchers.factory.WatchersBuilderFactory;
import com.chenkuan.watchers.factory.WatchersFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.lang.NonNull;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author chenkuan
 */

public class WatchersRegistrar implements ApplicationContextAware, ApplicationListener<ContextRefreshedEvent> {

    private static final Logger log = LoggerFactory.getLogger(WatchersRegistrar.class);

    /**
     * 缓存代理已包装、但当时 WatchersBuilder 尚未注册（初始化顺序靠后）的待注册项。
     * 在容器刷新完成后统一补注册，避免监控静默丢失。
     */
    private static final Map<String, PendingWatchers> PENDING = new ConcurrentHashMap<>();

    /**
     * 容器是否已完成刷新。刷新后 WatchersBuilder 注册表已稳定，
     * 此时再找不到 builder 说明确实没有匹配的实现，应直接告警而不是无限挂起。
     */
    private static volatile boolean refreshed = false;

    private ApplicationContext applicationContext;

    @Override
    public void setApplicationContext(@NonNull ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }

    /**
     * 容器刷新完成后补注册此前因 builder 未就绪而挂起的缓存监控。
     */
    @Override
    public void onApplicationEvent(@NonNull ContextRefreshedEvent event) {
        refreshed = true;
        if (PENDING.isEmpty()) {
            return;
        }
        for (Map.Entry<String, PendingWatchers> entry : PENDING.entrySet()) {
            String beanName = entry.getKey();
            PendingWatchers pending = entry.getValue();
            try {
                if (doCreateWatchers(beanName, pending.cacheBean, null, pending.clazz)) {
                    log.debug("deferred watchers registered for cache [{}]", beanName);
                } else {
                    log.warn("cache [{}] is not watched: no WatchersBuilder matched {} even after context refresh",
                            beanName, pending.clazz.getName());
                }
            } catch (RuntimeException e) {
                log.warn("failed to register watchers for cache [{}] after context refresh", beanName, e);
            } finally {
                PENDING.remove(beanName);
            }
        }
    }

    public static void createWatchers(String beanName, Object cacheBean, Class<?> clazz) {

        createWatchers(beanName, cacheBean, null, clazz);

    }

    private static void createWatchers(String beanName, Object cacheBean, CacheConfig cacheConfig, Class<?> clazz) {
        if (doCreateWatchers(beanName, cacheBean, cacheConfig, clazz)) {
            return;
        }
        if (refreshed) {
            // 容器已刷新完成，注册表稳定，此时仍无匹配 builder 说明确实不支持该缓存类型
            log.warn("cache [{}] is not watched: no WatchersBuilder matched {}",
                    beanName, clazz == null ? "null" : clazz.getName());
            return;
        }
        // builder 可能尚未初始化（@Watch 标注的 @Bean 早于 builder bean 创建），
        // 先挂起，等容器刷新完成后补注册，避免监控静默丢失
        PENDING.put(beanName, new PendingWatchers(cacheBean, clazz));
        log.debug("WatchersBuilder not ready for cache [{}], deferred registration until context refresh", beanName);
    }

    /**
     * @return true 表示已成功注册；false 表示当前找不到匹配的 WatchersBuilder
     */
    private static boolean doCreateWatchers(String beanName, Object cacheBean, CacheConfig cacheConfig, Class<?> clazz) {
        WatchersBuilder watchersBuilder = (WatchersBuilder) WatchersBuilderFactory.get(clazz);

        if (watchersBuilder == null) {
            return false;
        }

        Watchers watchers = watchersBuilder.buildWatchers(beanName, cacheBean, cacheConfig);
        WatchersFactory.registerCacheWatchers(beanName, watchers);
        return true;
    }

    /**
     * 待补注册的缓存信息。
     */
    private static final class PendingWatchers {
        private final Object cacheBean;
        private final Class<?> clazz;

        private PendingWatchers(Object cacheBean, Class<?> clazz) {
            this.cacheBean = cacheBean;
            this.clazz = clazz;
        }
    }


    public AbstractCacheProxy getCacheProxy(String cacheName) {
        Object bean = requireCacheBean(cacheName);
        if (!(bean instanceof AbstractCacheProxy)) {
            throw new IllegalStateException("cache bean is not a watchers proxy: " + cacheName);
        }
        return (AbstractCacheProxy) bean;
    }

    /**
     * 拷贝出一个相同配置的新缓存，此处可以改成由前端构造传入，目前这样实现更安全
     */
    public Object createCacheInstance(String cacheName, CacheConfig cacheConfig) {
        // 使用运行时代理类型解析 builder，避免 @Bean 声明返回 Cache 接口时 getType 匹配失败
        AbstractCacheProxy cacheProxy = getCacheProxy(cacheName);
        CacheExampleBuilder cacheExampleBuilder = (CacheExampleBuilder) CacheExampleBuilderFactory.get(cacheProxy.getClass());
        if (cacheExampleBuilder == null) {
            throw new IllegalArgumentException("缓存不存在" + cacheName);
        }
        return cacheExampleBuilder.buildCache(cacheConfig);
    }

    public void replaceCache(String cacheName, CacheConfig cacheConfig, Object newCache) {
        AbstractCacheProxy cacheProxy = getCacheProxy(cacheName);

        // 先切换代理内部实例，再以代理引用重建 Watchers，保证监控与容器 bean 始终一致
        cacheProxy.replaceCache(newCache);
        if (existsWatchers(cacheName)) {
            removeWatchers(cacheName);
        }
        createWatchers(cacheName, cacheProxy, cacheConfig, cacheProxy.getClass());
    }

    public void replaceCache(String cacheName, CacheConfig cacheConfig) {
        Object newCache = createCacheInstance(cacheName, cacheConfig);
        replaceCache(cacheName, cacheConfig, newCache);
    }

    /**
     * 写入单个条目。走代理的 put，双写窗口期内会同步到新实例
     */
    public void put(String cacheName, Object key, Object value) {
        Objects.requireNonNull(key, "key must not be null");
        Objects.requireNonNull(value, "value must not be null");
        AbstractCacheProxy proxy = getCacheProxy(cacheName);
        try {
            proxy.getClass().getMethod("put", Object.class, Object.class).invoke(proxy, key, value);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("unsupported cache type, cannot put: " + cacheName, e);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("failed to put cache entry: " + cacheName, e);
        }
    }

    /**
     * 批量写入条目。走代理的 putAll，双写窗口期内会同步到新实例
     */
    public void putAll(String cacheName, Map<?, ?> entries) {
        Objects.requireNonNull(entries, "entries must not be null");
        AbstractCacheProxy proxy = getCacheProxy(cacheName);
        try {
            proxy.getClass().getMethod("putAll", Map.class).invoke(proxy, entries);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("unsupported cache type, cannot putAll: " + cacheName, e);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("failed to put cache entries: " + cacheName, e);
        }
    }

    /**
     * 清空缓存
     */
    public void clearCache(String cacheName) {
        Object bean = requireCacheBean(cacheName);
        if (invokeNoArg(bean, "invalidateAll")) {
            return;
        }
        throw new IllegalStateException("unsupported cache type, cannot clear: " + cacheName);
    }

    /**
     * 按 key 失效
     */
    public void invalidate(String cacheName, Object key) {
        Objects.requireNonNull(key, "key must not be null");
        Object bean = requireCacheBean(cacheName);
        try {
            bean.getClass().getMethod("invalidate", Object.class).invoke(bean, key);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("unsupported cache type, cannot invalidate: " + cacheName, e);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("failed to invalidate cache key", e);
        }
    }

    /**
     * 按多个 key 失效
     */
    public void invalidateAll(String cacheName, Iterable<?> keys) {
        Objects.requireNonNull(keys, "keys must not be null");
        Object bean = requireCacheBean(cacheName);
        try {
            bean.getClass().getMethod("invalidateAll", Iterable.class).invoke(bean, keys);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("unsupported cache type, cannot invalidateAll: " + cacheName, e);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("failed to invalidate cache keys", e);
        }
    }

    /**
     * 清理过期缓存
     */
    public void cleanUp(String cacheName) {
        Object bean = requireCacheBean(cacheName);
        if (invokeNoArg(bean, "cleanUp")) {
            return;
        }
        throw new IllegalStateException("unsupported cache type, cannot cleanUp: " + cacheName);
    }

    /**
     * 读统计配置
     */
    public CacheStatsSnapshot getStats(String cacheName) {
        Object bean = requireCacheBean(cacheName);
        Object rawStats;
        try {
            Method statsMethod = bean.getClass().getMethod("stats");
            rawStats = statsMethod.invoke(bean);
        } catch (NoSuchMethodException e) {
            return null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("failed to read cache stats: " + cacheName, e);
        }
        if (rawStats == null) {
            return null;
        }
        return toStatsSnapshot(rawStats);
    }

    private Object requireCacheBean(String cacheName) {
        DefaultListableBeanFactory beanFactory = (DefaultListableBeanFactory) applicationContext.getAutowireCapableBeanFactory();
        if (!beanFactory.containsBean(cacheName)) {
            throw new IllegalArgumentException("cache bean not found: " + cacheName);
        }
        return beanFactory.getBean(cacheName);
    }

    private boolean invokeNoArg(Object bean, String methodName) {
        try {
            bean.getClass().getMethod(methodName).invoke(bean);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("failed to invoke " + methodName, e);
        }
    }

    private static CacheStatsSnapshot toStatsSnapshot(Object rawStats) {
        try {
            long hitCount = invokeLong(rawStats, "hitCount");
            long missCount = invokeLong(rawStats, "missCount");
            long loadSuccessCount = invokeLong(rawStats, "loadSuccessCount");
            long loadFailureCount = invokeLongOptional(rawStats, "loadFailureCount",
                    invokeLongOptional(rawStats, "loadExceptionCount", 0L));
            long totalLoadTime = invokeLong(rawStats, "totalLoadTime");
            long evictionCount = invokeLong(rawStats, "evictionCount");
            double hitRate = invokeDouble(rawStats, "hitRate");
            double missRate = invokeDouble(rawStats, "missRate");
            long requestCount = invokeLongOptional(rawStats, "requestCount", hitCount + missCount);
            return new CacheStatsSnapshot(
                    hitCount,
                    missCount,
                    loadSuccessCount,
                    loadFailureCount,
                    totalLoadTime,
                    evictionCount,
                    hitRate,
                    missRate,
                    requestCount
            );
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("failed to map cache stats", e);
        }
    }

    private static long invokeLong(Object target, String methodName) throws ReflectiveOperationException {
        return ((Number) target.getClass().getMethod(methodName).invoke(target)).longValue();
    }

    private static double invokeDouble(Object target, String methodName) throws ReflectiveOperationException {
        return ((Number) target.getClass().getMethod(methodName).invoke(target)).doubleValue();
    }

    private static long invokeLongOptional(Object target, String methodName, long fallback) {
        try {
            return invokeLong(target, methodName);
        } catch (ReflectiveOperationException e) {
            return fallback;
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
