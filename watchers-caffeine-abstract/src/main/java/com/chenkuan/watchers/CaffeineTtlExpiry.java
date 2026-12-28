package com.chenkuan.watchers;

import com.github.benmanes.caffeine.cache.Expiry;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 与 expireAfterWrite / expireAfterAccess 语义等价的 Expiry 实现。
 * <p>
 * 以自定义 Expiry 构建的缓存具备 {@code Policy.VarExpiration} 的按 key TTL 能力，
 * 供保留 TTL 的同步模式搬运剩余存活时间。
 * {@code Expiry} 三个方法的二进制签名在 Caffeine 2.x / 3.x 一致，本类可在抽象层编译。
 * <p>
 * 同时配置写过期与访问过期时，原生 Caffeine 的语义是「条目存活到写过期与访问过期
 * 两者中先到期的时刻」：写入/更新重置写到期时刻，读取重置访问到期时刻，取二者较小值。
 * Caffeine 自定义 Expiry 的 API 只给出当前剩余时长，读回调里无法直接区分
 * 「剩余短是因为写过期更早」还是「剩余短是因为很久没访问」，
 * 因此组合实现额外记录每个 key 的写到期时刻来精确还原该语义。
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

    /**
     * 同时配置写过期（writeTtl）与访问过期（accessTtl）的组合 Expiry。
     * <p>
     * 语义等价于同时调用 {@code expireAfterWrite} 与 {@code expireAfterAccess}：
     * 创建/更新时写到期时刻 = 当前时间 + writeTtl，剩余时长取写 TTL 与访问 TTL 的较小值；
     * 读取时访问到期时刻重置为当前时间 + accessTtl，剩余时长取
     * 「写到期时刻 - 当前时间」与访问 TTL 的较小值（写过期不因读取续期）。
     * <p>
     * 需要配合 {@link #onRemoved(Object)} 在条目移除时清理记录的写到期时刻
     */
    static CombinedExpiry combined(Duration writeTtl, Duration accessTtl) {
        return new CombinedExpiry(writeTtl.toNanos(), accessTtl.toNanos());
    }

    /**
     * 写过期与访问过期同时配置时的 Expiry 实现
     */
    static final class CombinedExpiry implements Expiry<Object, Object> {

        private final long writeNanos;
        private final long accessNanos;
        private final long initialNanos;
        /**
         * key -> 写过期到期时刻（与 Caffeine 回调的 currentTime 同一时钟）
         */
        private final ConcurrentHashMap<Object, Long> writeDeadlines = new ConcurrentHashMap<>();

        private CombinedExpiry(long writeNanos, long accessNanos) {
            this.writeNanos = writeNanos;
            this.accessNanos = accessNanos;
            this.initialNanos = Math.min(writeNanos, accessNanos);
        }

        @Override
        public long expireAfterCreate(Object key, Object value, long currentTime) {
            writeDeadlines.put(key, currentTime + writeNanos);
            return initialNanos;
        }

        @Override
        public long expireAfterUpdate(Object key, Object value, long currentTime, long currentDuration) {
            writeDeadlines.put(key, currentTime + writeNanos);
            return initialNanos;
        }

        @Override
        public long expireAfterRead(Object key, Object value, long currentTime, long currentDuration) {
            Long writeDeadline = writeDeadlines.get(key);
            //写到期时刻未知时保守按当前剩余处理（不因读续期）
            long writeRemaining = writeDeadline == null
                    ? currentDuration
                    : Math.max(0L, writeDeadline - currentTime);
            return Math.min(writeRemaining, accessNanos);
        }

        /**
         * 条目被移除（过期/淘汰/删除）时清理记录的写到期时刻
         */
        void onRemoved(Object key) {
            if (key != null) {
                writeDeadlines.remove(key);
            }
        }
    }
}
