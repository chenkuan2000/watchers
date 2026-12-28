package com.chenkuan.watchers.copy.mirror;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Policy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;

/**
 * Caffeine 3.x 缓存同步镜像：保留 TTL 的模式下把旧实例的剩余存活时间搬到新实例。
 * <p>
 * 本模块编译期绑定 3.x，固定过期策略直接使用 {@link Policy.FixedExpiration}
 * （{@code ageOf(key, TimeUnit)} / {@code getExpiresAfter(TimeUnit)}），不再反射适配。
 * <p>
 * <b>剩余 TTL 的计算覆盖写入、更新、读取三类事件</b>：
 * <ul>
 *   <li>写过期（{@code expireAfterWrite}）：创建与更新都会重置年龄，
 *       {@code ageOf} 返回距最近一次写入的时长，剩余 = 配置 TTL - age；</li>
 *   <li>访问过期（{@code expireAfterAccess}）：读取也会刷新年龄，
 *       同样按「配置 TTL - age」计算，读续期已被计入；</li>
 *   <li>两者同时配置：实际生效的是更小的剩余时间，分别计算后取最小值，
 *       任一策略已到期（剩余 &lt;= 0）即视为过期；</li>
 *   <li>自定义 Expiry（VarExpiration）：直接读 {@code getExpiresAfter(key)}，
 *       创建/更新/读取的自定义时长已由缓存自身维护。</li>
 * </ul>
 *
 * @author chenkuan
 */
public class Caffeine3CacheMirror extends AbstractCaffeineCacheMirror {

    private static final Logger log = LoggerFactory.getLogger(Caffeine3CacheMirror.class);

    public Caffeine3CacheMirror(MirrorContext cacheCamp) {
        super(cacheCamp);
    }

    /**
     * 单 key 搬运失败不影响整体拷贝：该 key 按新实例完整 TTL 计时
     */
    @Override
    protected void carryOverRemainingTtl(Object key) {
        try {
            super.carryOverRemainingTtl(key);
        } catch (RuntimeException e) {
            log.warn("failed to carry over remaining TTL for key [{}]", key, e);
        }
    }

    /**
     * 旧实例 key 的剩余存活时间（毫秒）；不可知返回 null。
     * 写过期与访问过期同时配置时取两者更小的剩余时间；都没有时读 VarExpiration
     */
    @Override
    protected Long remainingTtlOfOld(Object key) {
        Long writeRemaining = remainingOfFixedPolicy(key, writeExpirationOf(oldCache));
        Long accessRemaining = remainingOfFixedPolicy(key, accessExpirationOf(oldCache));
        if (writeRemaining != null && accessRemaining != null) {
            return Math.min(writeRemaining, accessRemaining);
        }
        if (writeRemaining != null) {
            return writeRemaining;
        }
        if (accessRemaining != null) {
            return accessRemaining;
        }
        Policy.VarExpiration<Object, Object> varPolicy = varExpirationOf(oldCache);
        if (varPolicy != null) {
            OptionalLong left = varPolicy.getExpiresAfter(key, TimeUnit.MILLISECONDS);
            return left.isPresent() ? left.getAsLong() : null;
        }
        return null;
    }

    /**
     * TTL 基准以旧缓存为准：取旧缓存写过期 TTL（配置值），无写过期时取访问过期 TTL；
     * 缓冲期按写入时刻起算，访问过期下读取续期带来的偏差属已知边界；
     * 都拿不到时回退新配置 TTL（写过期优先，其次访问过期），仍不可知返回 -1
     */
    @Override
    protected long bufferTtlBaselineMillis() {
        Long oldTtl = configuredTtlOf(writeExpirationOf(oldCache), accessExpirationOf(oldCache));
        if (oldTtl != null) {
            return oldTtl;
        }
        return newConfigTtlBaselineMillis();
    }

    /**
     * 取旧实例的固定写过期策略；没有则返回 null
     */
    private static Policy.FixedExpiration<Object, Object> writeExpirationOf(
            com.github.benmanes.caffeine.cache.Cache<Object, Object> cache) {
        return cache.policy().expireAfterWrite().orElse(null);
    }

    /**
     * 取旧实例的固定访问过期策略（读也会刷新过期时间）；没有则返回 null
     */
    private static Policy.FixedExpiration<Object, Object> accessExpirationOf(
            Cache<Object, Object> cache) {
        return cache.policy().expireAfterAccess().orElse(null);
    }

    private static Policy.VarExpiration<Object, Object> varExpirationOf(
            com.github.benmanes.caffeine.cache.Cache<Object, Object> cache) {
        return cache.policy().expireVariably().orElse(null);
    }

    /**
     * 单个固定策略（写过期或访问过期）下 key 的剩余存活时间；策略为空返回 null。
     * 剩余时间 = 配置 TTL - 当前 age（写入/更新重置写年龄，读取刷新访问年龄）
     */
    private static Long remainingOfFixedPolicy(Object key, Policy.FixedExpiration<Object, Object> policy) {
        if (policy == null) {
            return null;
        }
        OptionalLong age = policy.ageOf(key, TimeUnit.MILLISECONDS);
        if (!age.isPresent()) {
            //旧实例中已到期/不存在
            return 0L;
        }
        return policy.getExpiresAfter(TimeUnit.MILLISECONDS) - age.getAsLong();
    }

    /**
     * 读固定策略配置的 TTL（毫秒）；写过期优先，其次访问过期，都没有返回 null
     */
    private static Long configuredTtlOf(Policy.FixedExpiration<Object, Object> writePolicy,
                                        Policy.FixedExpiration<Object, Object> accessPolicy) {
        if (writePolicy != null) {
            return writePolicy.getExpiresAfter(TimeUnit.MILLISECONDS);
        }
        if (accessPolicy != null) {
            return accessPolicy.getExpiresAfter(TimeUnit.MILLISECONDS);
        }
        return null;
    }
}
