package com.chenkuan.watchers;

import com.github.benmanes.caffeine.cache.Expiry;

import java.time.Duration;

/**
 * 与 expireAfterWrite / expireAfterAccess 语义等价的 Expiry 实现。
 * <p>
 * 以自定义 Expiry 构建的缓存具备 {@code Policy.VarExpiration} 的按 key TTL 能力，
 * 供保留 TTL 的同步模式搬运剩余存活时间。
 * {@code Expiry} 三个方法的二进制签名在 Caffeine 2.x / 3.x 一致，本类可在抽象层编译。
 *
 * @author chenkuan
 */
final class CaffeineTtlExpiry {

    private CaffeineTtlExpiry() {
    }

    /**
     * @param ttl         配置的过期时长
     * @param resetOnRead true 等价访问过期（读取重置为完整 TTL）；false 等价写过期（读取不续期）
     */
    static Expiry<Object, Object> of(Duration ttl, boolean resetOnRead) {
        final long ttlNanos = ttl.toNanos();
        return new Expiry<Object, Object>() {
            @Override
            public long expireAfterCreate(Object key, Object value, long currentTime) {
                return ttlNanos;
            }

            @Override
            public long expireAfterUpdate(Object key, Object value, long currentTime, long currentDuration) {
                return ttlNanos;
            }

            @Override
            public long expireAfterRead(Object key, Object value, long currentTime, long currentDuration) {
                return resetOnRead ? ttlNanos : currentDuration;
            }
        };
    }
}
