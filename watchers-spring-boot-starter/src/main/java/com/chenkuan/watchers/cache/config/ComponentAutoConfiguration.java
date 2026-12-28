package com.chenkuan.watchers.cache.config;

import com.chenkuan.watchers.Caffeine2CacheBuilder;
import com.chenkuan.watchers.Caffeine2CacheMirrorRegistrar;
import com.chenkuan.watchers.Caffeine2CacheProxyFactory;
import com.chenkuan.watchers.Caffeine2WatchersBuilder;
import com.chenkuan.watchers.Caffeine3CacheBuilder;
import com.chenkuan.watchers.Caffeine3CacheMirrorRegistrar;
import com.chenkuan.watchers.Caffeine3CacheProxyFactory;
import com.chenkuan.watchers.Caffeine3WatchersBuilder;
import com.chenkuan.watchers.Guava21CacheMirrorRegistrar;
import com.chenkuan.watchers.Guava21CacheProxyFactory;
import com.chenkuan.watchers.Guava21WatchersBuilder;
import com.chenkuan.watchers.Guava23CacheMirrorRegistrar;
import com.chenkuan.watchers.Guava23CacheProxyFactory;
import com.chenkuan.watchers.Guava23WatchersBuilder;
import com.chenkuan.watchers.GuavaCacheBuilder;
import com.chenkuan.watchers.cache.starter.EnableCacheWatchersRegistrar;
import com.chenkuan.watchers.cache.aspect.WatchAspect;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.CacheSyncService;
import com.chenkuan.watchers.copy.task.TaskManager;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.annotation.Order;

/**
 * 核心组件装配（starter 层）：把 core 的编排组件与各版本模块的
 * 构建器 / 监控 builder / 代理工厂 / 镜像注册器装配到一起。
 * 直接上加@EnableCacheWatchers，且watchers.enable不为false时，watchers生效。
 * <p>
 * 版本判别用「对应版本独有」的特征类做 {@code @ConditionalOnClass}，
 * 不依赖 Bean 解析顺序，使用方自行 {@code @Import} 也不会静默跳过。
 * Caffeine 2.x / 3.x 的特征类天然互斥，同名 Bean 只会装配其中一个。
 *
 * @author chenkuan
 */
@Configuration
@ConditionalOnProperty(name = EnableCacheWatchersRegistrar.ENABLED_PROPERTY, havingValue = "true")
public class ComponentAutoConfiguration {

    /**
     * Guava 都有
     */
    private static final String GUAVA = "com.google.common.cache.CacheBuilder";

    // ==================== Caffeine 2.x ====================

    @Order(1)
    @ConditionalOnClass(name = Caffeine2CacheProxyFactory.VERSION_MARKER)
    @Bean("caffeineCacheBuilder")
    public Caffeine2CacheBuilder caffeine2CacheBuilder() {
        return new Caffeine2CacheBuilder();
    }

    @Order(1)
    @DependsOn("caffeineCacheBuilder")
    @ConditionalOnClass(name = Caffeine2CacheProxyFactory.VERSION_MARKER)
    @Bean("caffeineWatchersBuilder")
    public Caffeine2WatchersBuilder caffeine2WatchersBuilder() {
        return new Caffeine2WatchersBuilder();
    }

    @Order(1)
    @ConditionalOnClass(name = Caffeine2CacheProxyFactory.VERSION_MARKER)
    @Bean("caffeineCacheProxyFactory")
    public Caffeine2CacheProxyFactory caffeine2CacheProxyFactory() {
        return new Caffeine2CacheProxyFactory();
    }

    @Order(1)
    @ConditionalOnClass(name = Caffeine2CacheProxyFactory.VERSION_MARKER)
    @Bean("caffeineCacheMirrorRegistrar")
    public Caffeine2CacheMirrorRegistrar caffeine2CacheMirrorRegistrar() {
        return new Caffeine2CacheMirrorRegistrar();
    }

    // ==================== Caffeine 3.x ====================

    @Order(1)
    @ConditionalOnClass(name = Caffeine3CacheProxyFactory.VERSION_MARKER)
    @Bean("caffeineCacheBuilder")
    public Caffeine3CacheBuilder caffeine3CacheBuilder() {
        return new Caffeine3CacheBuilder();
    }

    @Order(1)
    @DependsOn("caffeineCacheBuilder")
    @ConditionalOnClass(name = Caffeine3CacheProxyFactory.VERSION_MARKER)
    @Bean("caffeineWatchersBuilder")
    public Caffeine3WatchersBuilder caffeine3WatchersBuilder() {
        return new Caffeine3WatchersBuilder();
    }

    @Order(1)
    @ConditionalOnClass(name = Caffeine3CacheProxyFactory.VERSION_MARKER)
    @Bean("caffeineCacheProxyFactory")
    public Caffeine3CacheProxyFactory caffeine3CacheProxyFactory() {
        return new Caffeine3CacheProxyFactory();
    }

    @Order(1)
    @ConditionalOnClass(name = Caffeine3CacheProxyFactory.VERSION_MARKER)
    @Bean("caffeineCacheMirrorRegistrar")
    public Caffeine3CacheMirrorRegistrar caffeine3CacheMirrorRegistrar() {
        return new Caffeine3CacheMirrorRegistrar();
    }

    // ==================== Guava ====================

    @Order(1)
    @ConditionalOnClass(name = GUAVA)
    @Bean("guavaCacheBuilder")
    public GuavaCacheBuilder guavaCacheBuilder() {
        return new GuavaCacheBuilder();
    }

    @Order(1)
    @DependsOn("guavaCacheBuilder")
    @ConditionalOnClass(name = GUAVA)
    @ConditionalOnMissingClass(Guava23CacheProxyFactory.VERSION_MARKER)
    @Bean("guavaWatchersBuilder")
    public Guava21WatchersBuilder guava21WatchersBuilder() {
        return new Guava21WatchersBuilder();
    }

    @Order(1)
    @DependsOn("guavaCacheBuilder")
    @ConditionalOnClass(name = Guava23CacheProxyFactory.VERSION_MARKER)
    @Bean("guavaWatchersBuilder")
    public Guava23WatchersBuilder guava23WatchersBuilder() {
        return new Guava23WatchersBuilder();
    }

    /**
     * 23.x 工厂项必须先于 21.x 注册：21.x 不做版本判否，靠注册顺序兜底
     */
    @Order(1)
    @ConditionalOnClass(name = Guava23CacheProxyFactory.VERSION_MARKER)
    @Bean("guava23CacheProxyFactory")
    public Guava23CacheProxyFactory guava23CacheProxyFactory() {
        return new Guava23CacheProxyFactory();
    }

    @Order(1)
    @DependsOn("guava23CacheProxyFactory")
    @ConditionalOnClass(name = GUAVA)
    @ConditionalOnMissingClass(Guava23CacheProxyFactory.VERSION_MARKER)
    @Bean("guava21CacheProxyFactory")
    public Guava21CacheProxyFactory guava21CacheProxyFactory() {
        return new Guava21CacheProxyFactory();
    }

    @Order(1)
    @ConditionalOnClass(name = GUAVA)
    @ConditionalOnMissingClass(Guava23CacheProxyFactory.VERSION_MARKER)
    @Bean("guavaCacheMirrorRegistrar")
    public Guava21CacheMirrorRegistrar guava21CacheMirrorRegistrar() {
        return new Guava21CacheMirrorRegistrar();
    }

    @Order(1)
    @ConditionalOnClass(name = Guava23CacheProxyFactory.VERSION_MARKER)
    @Bean("guavaCacheMirrorRegistrar")
    public Guava23CacheMirrorRegistrar guava23CacheMirrorRegistrar() {
        return new Guava23CacheMirrorRegistrar();
    }

    // ==================== core 编排组件 ====================

    @Order(1)
    @Bean("taskManager")
    public TaskManager taskManager() {
        return new TaskManager();
    }

    @Order(1)
    @DependsOn({"watchersRegistrar", "taskManager"})
    @Bean("cacheSyncService")
    public CacheSyncService cacheSyncService(WatchersRegistrar watchersRegistrar,
                                             TaskManager taskManager) {
        return new CacheSyncService(watchersRegistrar, taskManager);
    }

    @Order(1)
    @Bean("watchersRegistrar")
    public WatchersRegistrar watchersRegistrar() {
        return new WatchersRegistrar();
    }

    /**
     * 工厂注册收口 Bean：强制实例化当前类路径上存在的全部版本工厂 / 镜像注册 Bean
     * （触发各自 afterPropertiesSet 完成注册）。用 ObjectProvider 延迟取值，
     * 条件不满足的版本 Bean 不存在时直接跳过，不会报缺 Bean。
     * <p>
     * 必须早于 watchAspect：@Watch 标注的业务 @Bean 可能先于自动配置里的版本工厂
     * Bean 实例化，若切面先就位而代理工厂尚未注册，包装会 fail-open 静默丢失监控。
     */
    @Bean("cacheFactoryBootstrap")
    public CacheFactoryBootstrap cacheFactoryBootstrap(
            org.springframework.beans.factory.ObjectProvider<Caffeine2CacheProxyFactory> caffeine2Proxy,
            org.springframework.beans.factory.ObjectProvider<Caffeine3CacheProxyFactory> caffeine3Proxy,
            org.springframework.beans.factory.ObjectProvider<Guava23CacheProxyFactory> guava23Proxy,
            org.springframework.beans.factory.ObjectProvider<Guava21CacheProxyFactory> guava21Proxy,
            org.springframework.beans.factory.ObjectProvider<Caffeine2CacheMirrorRegistrar> caffeine2Mirror,
            org.springframework.beans.factory.ObjectProvider<Caffeine3CacheMirrorRegistrar> caffeine3Mirror,
            org.springframework.beans.factory.ObjectProvider<Guava21CacheMirrorRegistrar> guava21Mirror,
            org.springframework.beans.factory.ObjectProvider<Guava23CacheMirrorRegistrar> guava23Mirror) {
        caffeine2Proxy.ifAvailable(f -> { });
        caffeine3Proxy.ifAvailable(f -> { });
        //Guava 23 先于 21 触发：21 不做版本判否，靠注册顺序兜底
        guava23Proxy.ifAvailable(f -> { });
        guava21Proxy.ifAvailable(f -> { });
        caffeine2Mirror.ifAvailable(f -> { });
        caffeine3Mirror.ifAvailable(f -> { });
        guava21Mirror.ifAvailable(f -> { });
        guava23Mirror.ifAvailable(f -> { });
        return new CacheFactoryBootstrap();
    }

    /**
     * 切面显式依赖工厂收口 Bean，保证创建切面时全部版本工厂已注册
     */
    @Order(1)
    @DependsOn({"watchersRegistrar", "cacheFactoryBootstrap"})
    @Bean("watchAspect")
    public WatchAspect watchAspect(WatchersRegistrar watchersRegistrar) {
        return new WatchAspect(watchersRegistrar);
    }

    /**
     * 空标记 Bean：仅用于让 watchAspect 以 DependsOn 挂住「全部工厂已注册」这一时点
     */
    public static final class CacheFactoryBootstrap {
    }

}
