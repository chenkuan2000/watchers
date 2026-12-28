package com.chenkuan.watchers;

/**
 * Caffeine 2.x 缓存实例构建器。
 * <p>
 * 构建参数全部走 {@link CaffeineCacheBuilder} 的公共骨架；
 * 2.x 不提供按 key TTL 能力（设计决策：不迁移 TTL），
 * {@code buildCacheWithPerKeyTtl} 沿用父类默认回退普通构建。
 *
 * @author chenkuan
 */
public class Caffeine2CacheBuilder extends CaffeineCacheBuilder {
}
