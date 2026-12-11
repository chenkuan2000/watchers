package com.chenkuan.watchers.cache;

import com.chenkuan.watchers.Caffeine2WatchersBuilder;
import com.chenkuan.watchers.Caffeine3WatchersBuilder;
import com.chenkuan.watchers.Guava21WatchersBuilder;
import com.chenkuan.watchers.Guava23WatchersBuilder;
import com.chenkuan.watchers.cache.aspect.WatchAspect;
import com.chenkuan.watchers.cache.builder.CaffeineCacheBuilder;
import com.chenkuan.watchers.cache.builder.GuavaCacheBuilder;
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
 * 核心组件装配。
 * <p>
 * 整个类只在 {@code @EnableCacheWatchers} 生效时才装配：开关由
 * {@link EnableCacheWatchersRegistrar} 判定（注解存在 + {@code watchers.enable} 未关闭），
 * 满足才写入内部标记属性 {@link EnableCacheWatchersRegistrar#ENABLED_PROPERTY}；
 * 这里以该属性为前提，未启用时本类所有 Bean 都不会创建，{@code @Watch} 也就不会被拦截。
 *
 * @author chenkuan
 */
@Configuration
@ConditionalOnProperty(name = EnableCacheWatchersRegistrar.ENABLED_PROPERTY, havingValue = "true")
public class ComponentAutoConfiguration {

    @Order(1)
    @ConditionalOnClass(name = CacheVersionMarker.CAFFEINE)
    @Bean("caffeineCacheBuilder")
    public CaffeineCacheBuilder caffeineCacheBuilder() {
        return new CaffeineCacheBuilder();
    }

    /**
     * 版本判别直接看版本标记类，不依赖 {@code @ConditionalOnBean(FeatureCaffeine2)}。
     * <p>
     * 后者要求 Feature 配置先于本配置被解析，靠 {@code @Order} 与自动配置排序维持；
     * 一旦使用方自行 {@code @Import} 且顺序相反，本方法会被静默跳过，
     * 导致 {@code WatchersBuilderFactory} 里没有 caffeine 实现，监控静默丢失。
     * <p>
     * 两个条件都是「对应版本独有」的类，天然互斥，无需再额外判否。
     */
    @Order(1)
    @DependsOn("caffeineCacheBuilder")
    @ConditionalOnClass(name = CacheVersionMarker.CAFFEINE2)
    @Bean("caffeineWatchersBuilder")
    public Caffeine2WatchersBuilder caffeine2WatchersBuilder() {
        return new Caffeine2WatchersBuilder();
    }

    @Order(1)
    @DependsOn("caffeineCacheBuilder")
    @ConditionalOnClass(name = CacheVersionMarker.CAFFEINE3)
    @Bean("caffeineWatchersBuilder")
    public Caffeine3WatchersBuilder caffeine3WatchersBuilder() {
        return new Caffeine3WatchersBuilder();
    }

    @Order(1)
    @ConditionalOnClass(name = CacheVersionMarker.GUAVA)
    @Bean("guavaCacheBuilder")
    public GuavaCacheBuilder guavaCacheBuilder() {
        return new GuavaCacheBuilder();
    }

    @Order(1)
    @DependsOn("guavaCacheBuilder")
    @ConditionalOnClass(name = CacheVersionMarker.GUAVA)
    @ConditionalOnMissingClass(CacheVersionMarker.GUAVA23)
    @Bean("guavaWatchersBuilder")
    public Guava21WatchersBuilder guava21WatchersBuilder() {
        return new Guava21WatchersBuilder();
    }

    @Order(1)
    @DependsOn("guavaCacheBuilder")
    @ConditionalOnClass(name = CacheVersionMarker.GUAVA23)
    @Bean("guavaWatchersBuilder")
    public Guava23WatchersBuilder guava23WatchersBuilder() {
        return new Guava23WatchersBuilder();
    }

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

    @Order(1)
    @Bean("watchAspect")
    public WatchAspect watchAspect() {
        return new WatchAspect();
    }

}