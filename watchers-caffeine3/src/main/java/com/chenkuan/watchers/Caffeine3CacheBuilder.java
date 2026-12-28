package com.chenkuan.watchers;

/**
 * Caffeine 3.x 缓存实例构建器。
 * <p>
 * 保留 TTL 的同步模式使用：单独配置了写过期或访问过期时，
 * 用自定义 Expiry 构建（写过期：创建/更新按配置 TTL、读取不续期；访问过期：创建/更新/读取均按配置 TTL），
 * 使新实例具备按 key 设置剩余 TTL 的能力（Policy.VarExpiration）。
 * 同时配置写/访问过期（Expiry 无法精确表达两者取更小值的语义）或都未配置时回退普通构建（不迁移 TTL）。
 *
 * @author chenkuan
 */
public class Caffeine3CacheBuilder extends CaffeineCacheBuilder {

    @Override
    public Object buildCacheWithPerKeyTtl(CacheConfig cacheConfig) {
        boolean hasWrite = cacheConfig.getExpireAfterWrite() != null;
        boolean hasAccess = cacheConfig.getExpireAfterAccess() != null;
        //仅单独配置一种过期时构建 Expiry 缓存，获得按 key TTL 能力
        if (hasWrite ^ hasAccess) {
            return doBuild(cacheConfig, true);
        }
        return doBuild(cacheConfig, false);
    }
}
