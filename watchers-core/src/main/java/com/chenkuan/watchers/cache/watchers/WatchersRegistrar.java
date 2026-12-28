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
import org.springframework.beans.factory.DisposableBean;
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

public class WatchersRegistrar implements ApplicationContextAware, ApplicationListener<ContextRefreshedEvent>,
        DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(WatchersRegistrar.class);

    /**
     * 缓存代理已包装、但当时 WatchersBuilder 尚未注册（初始化顺序靠后）的待注册项。
     * 在容器刷新完成后统一补注册，避免监控静默丢失。
     * <p>
     * 实例字段：每个 Spring Context 的 WatchersRegistrar 各自独立，互不污染。
     */
    private final Map<String, PendingWatchers> pending = new ConcurrentHashMap<>();

    /**
     * 本容器是否已完成刷新。刷新后 WatchersBuilder 注册表已稳定，
     * 此时再找不到 builder 说明确实没有匹配的实现，应直接告警而不是无限挂起。
     * 容器关闭（{@link #destroy()}）时复位。
     */
    private volatile boolean refreshed = false;

    /**
     * 本上下文持有的 Watchers 注册表（实例级，不跨 Context 共享）
     */
    private final WatchersFactory watchersFactory = new WatchersFactory();

    private ApplicationContext applicationContext;

    @Override
    public void setApplicationContext(@NonNull ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }

    /**
     * 容器刷新完成后补注册此前因 builder 未就绪而挂起的缓存监控。
     * 只处理本容器发出的刷新事件，子容器事件不改变本容器状态。
     */
    @Override
    public void onApplicationEvent(@NonNull ContextRefreshedEvent event) {
        if (applicationContext != null && event.getApplicationContext() != applicationContext) {
            return;
        }
        refreshed = true;
        if (pending.isEmpty()) {
            return;
        }
        for (Map.Entry<String, PendingWatchers> entry : pending.entrySet()) {
            String beanName = entry.getKey();
            PendingWatchers deferred = entry.getValue();
            try {
                if (doCreateWatchers(beanName, deferred.cacheBean, null, deferred.clazz)) {
                    log.debug("deferred watchers registered for cache [{}]", beanName);
                } else {
                    log.warn("cache [{}] is not watched: no WatchersBuilder matched {} even after context refresh",
                            beanName, deferred.clazz.getName());
                }
            } catch (RuntimeException e) {
                log.warn("failed to register watchers for cache [{}] after context refresh", beanName, e);
            } finally {
                pending.remove(beanName);
            }
        }
    }

    public void createWatchers(String beanName, Object cacheBean, Class<?> clazz) {
        createWatchers(beanName, cacheBean, null, clazz);
    }

    private void createWatchers(String beanName, Object cacheBean, CacheConfig cacheConfig, Class<?> clazz) {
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
        pending.put(beanName, new PendingWatchers(cacheBean, clazz));
        log.debug("WatchersBuilder not ready for cache [{}], deferred registration until context refresh", beanName);
    }

    /**
     * @return true 表示已成功注册；false 表示当前找不到匹配的 WatchersBuilder
     */
    private boolean doCreateWatchers(String beanName, Object cacheBean, CacheConfig cacheConfig, Class<?> clazz) {
        WatchersBuilder watchersBuilder = (WatchersBuilder) WatchersBuilderFactory.get(clazz);

        if (watchersBuilder == null) {
            return false;
        }

        // 传入拷贝：builder 会回填 cacheType / cacheVersion，不能修改调用方持有的配置对象
        Watchers watchers = watchersBuilder.buildWatchers(beanName, cacheBean,
                cacheConfig == null ? null : cacheConfig.copy());
        watchersFactory.registerCacheWatchers(beanName, watchers);
        return true;
    }

    /**
     * 容器关闭时复位实例状态，避免复用同一实例（如测试）时残留上一轮容器的数据
     */
    @Override
    public void destroy() {
        refreshed = false;
        pending.clear();
        watchersFactory.clear();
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
     * 缓存 bean 是否存在（不抛异常）。供 Manager 层做「不存在即空操作」的入口判断；
     * 内部同步流程仍走 {@link #getCacheProxy} 的严格校验
     */
    public boolean existsCacheBean(String cacheName) {
        if (cacheName == null || applicationContext == null) {
            return false;
        }
        return applicationContext.containsBean(cacheName);
    }

    /**
     * 拷贝出一个相同配置的新缓存，此处可以改成由前端构造传入，目前这样实现更安全。
     * <p>
     * 统计开关未显式指定时，探测原缓存的真实状态并跟随：
     * 原缓存未开统计，新缓存也不开，避免热替换悄悄改变原缓存行为
     */
    public Object createCacheInstance(String cacheName, CacheConfig cacheConfig) {
        return createCacheInstance(cacheName, cacheConfig, false);
    }

    /**
     * @param perKeyTtl 是否需要新实例具备按 key 设置剩余 TTL 的能力（保留 TTL 的同步模式）。
     *                  Caffeine 3.x 以 Expiry 构建；2.x / Guava 无此能力，回退普通构建
     */
    public Object createCacheInstance(String cacheName, CacheConfig cacheConfig, boolean perKeyTtl) {
        // 使用运行时代理类型解析 builder，避免 @Bean 声明返回 Cache 接口时 getType 匹配失败
        AbstractCacheProxy cacheProxy = getCacheProxy(cacheName);
        CacheExampleBuilder cacheExampleBuilder = (CacheExampleBuilder) CacheExampleBuilderFactory.get(cacheProxy.getClass());
        if (cacheExampleBuilder == null) {
            throw new IllegalArgumentException("缓存不存在" + cacheName);
        }
        //入口防御拷贝：不修改调用方传入的配置对象
        CacheConfig effectiveConfig = cacheConfig.copy();
        //类型与版本由后端从原缓存代理强制覆盖，前端传入无效（各代理装配时即确定，直接返回常量）
        effectiveConfig.setCacheType(cacheProxy.cacheType());
        effectiveConfig.setCacheVersion(cacheProxy.cacheVersion());
        if (effectiveConfig.getRecordStats() == null) {
            //各版本代理在装配时已确定类型，直接用自身 API 回答，不做跨版本反射嗅探
            effectiveConfig.setRecordStats(cacheProxy.isRecordingStats());
        }
        return perKeyTtl
                ? cacheExampleBuilder.buildCacheWithPerKeyTtl(effectiveConfig)
                : cacheExampleBuilder.buildCache(effectiveConfig);
    }

    public void replaceCache(String cacheName, CacheConfig cacheConfig, Object newCache) {
        AbstractCacheProxy cacheProxy = getCacheProxy(cacheName);

        // 「摘双写 → 切实例 → 重建监控」在代理的同一个切换临界区内完成：
        // 业务写要么整体落旧实例（含双写）要么整体落新实例，无丢写窗口；
        // 监控重建也在锁内，查询不会看到「缓存消失」的中间态
        cacheProxy.switchAtomically(newCache, () -> rebuildWatchers(cacheName, cacheProxy, cacheConfig));
    }

    /**
     * 以代理引用重建 Watchers，保证监控与容器 bean 始终一致。
     * 由切换临界区回调，不要脱离临界区单独调用。
     * <p>
     * 直接覆盖注册而不是「先删后建」：注册表是 ConcurrentHashMap，put 原子替换，
     * 监控查询在切换期间始终能拿到一个可用的 Watchers，没有「缓存消失」中间态
     */
    private void rebuildWatchers(String cacheName, AbstractCacheProxy cacheProxy, CacheConfig cacheConfig) {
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
        getCacheProxy(cacheName).put(key, value);
    }

    /**
     * 批量写入条目。走代理的 putAll，双写窗口期内会同步到新实例
     */
    public void putAll(String cacheName, Map<?, ?> entries) {
        Objects.requireNonNull(entries, "entries must not be null");
        getCacheProxy(cacheName).putAll(entries);
    }

    /**
     * 清空缓存
     */
    public void clearCache(String cacheName) {
        getCacheProxy(cacheName).invalidateAll();
    }

    /**
     * 按 key 失效
     */
    public void invalidate(String cacheName, Object key) {
        Objects.requireNonNull(key, "key must not be null");
        getCacheProxy(cacheName).invalidate(key);
    }

    /**
     * 按多个 key 失效
     */
    public void invalidateAll(String cacheName, Iterable<?> keys) {
        Objects.requireNonNull(keys, "keys must not be null");
        getCacheProxy(cacheName).invalidateAll(keys);
    }

    /**
     * 清理过期缓存
     */
    public void cleanUp(String cacheName) {
        getCacheProxy(cacheName).cleanUp();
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
        watchersFactory.removeCacheWatchers(cacheName);
    }


    /**
     * 获取CacheWatchers
     */
    public Map<String, Watchers> getWatchers() {
        return watchersFactory.getCacheWatchers();
    }


    /**
     * 获取CacheWatchers
     */
    public Watchers getWatchers(String cacheName) {
        return watchersFactory.getCacheWatchers(cacheName);
    }

    /**
     * 判断CacheWatchers是否存在
     */
    public boolean existsWatchers(String cacheName) {
        return watchersFactory.getCacheWatchers(cacheName) != null;
    }


}
