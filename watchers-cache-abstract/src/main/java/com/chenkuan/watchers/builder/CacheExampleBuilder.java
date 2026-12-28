package com.chenkuan.watchers.builder;

import com.chenkuan.watchers.CacheConfig;

/**
 * @author chenkuan
 */
public interface CacheExampleBuilder {

    Object buildCache(CacheConfig cacheConfig);

    /**
     * 构建支持按 key 设置剩余 TTL 的新缓存（供保留 TTL 的同步模式使用）。
     * <p>
     * 默认回退普通构建：无法提供按 key TTL 能力的实现（Caffeine 2.x、Guava）
     * 不迁移 TTL，条目按新缓存的完整 TTL 计时。
     *
     * @param cacheConfig 新缓存配置
     * @return 新缓存实例
     */
    default Object buildCacheWithPerKeyTtl(CacheConfig cacheConfig) {
        return buildCache(cacheConfig);
    }

    /**
     * 把本构建器注册到 {@code CacheExampleBuilderFactory}（key 为对应缓存的抽象代理类型）。
     * <p>
     * Spring 装配时由 {@code InitializingBean#afterPropertiesSet} 回调；
     * 非 Spring 场景（如直接 new 代理的测试）由使用方显式调用。
     * 默认空实现：不需要注册表的构建器可不覆写
     */
    default void register() {
    }

    /**
     * 从 {@code CacheExampleBuilderFactory} 注销本构建器（带 owner 校验，只移除自己）。
     * 容器关闭（DisposableBean#destroy）或测试清理时调用
     */
    default void unregister() {
    }
}
