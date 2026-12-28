package com.chenkuan.watchers.copy.mirror;

import com.google.common.cache.Cache;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentMap;

/**
 * Guava 缓存同步镜像的公共层：持有新旧实例，提供与版本无关的拷贝与写原语。
 * <p>
 * <b>TTL 已知限制</b>：Guava 无按 key 查询/设置剩余存活时间的公开 API，
 * 不迁移 TTL（设计决策）：拷贝与回放都重置写入时间，按新实例完整 TTL 计时，
 * 过期条目由新实例自身的 TTL 策略自然淘汰。
 * <p>
 * 21.x 与 23.x 的 {@code Cache} 公开 API 二进制一致，公共逻辑在本层实现一次，
 * 版本子类（{@code Guava21CacheMirror} / {@code Guava23CacheMirror}）
 * 只负责把自身代理类型注册到镜像工厂。
 *
 * @author chenkuan
 */
public abstract class AbstractGuavaCacheMirror extends AbstractCacheMirror {

    protected final Cache<Object, Object> oldCache;
    protected final Cache<Object, Object> newCache;

    @SuppressWarnings("unchecked")
    protected AbstractGuavaCacheMirror(MirrorContext cacheCamp) {
        super(cacheCamp);
        this.oldCache = (Cache<Object, Object>) cacheCamp.getOldCache();
        this.newCache = (Cache<Object, Object>) cacheCamp.getNewCache();
    }

    /**
     * 遍历旧实例活视图拷贝存量（不是原子快照）。
     * 一律使用 putIfAbsent（不覆盖语义）：FULL 双写先于拷贝开启，双写已写入的新值优先；
     * 其余拷贝模式下新实例为空，putIfAbsent 等同 put。
     */
    @Override
    public void copyEntries() {
        ConcurrentMap<Object, Object> liveView = oldCache.asMap();
        ConcurrentMap<Object, Object> target = newCache.asMap();
        for (Map.Entry<Object, Object> entry : liveView.entrySet()) {
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            //双写已写入的新值优先，拷贝的旧值不得覆盖
            target.putIfAbsent(entry.getKey(), value);
        }
    }

    /**
     * Guava 无按 key TTL 能力：回退普通写入，按新实例完整 TTL 计时
     */
    @Override
    protected void putToNewWithTtl(Object key, Object value, long remainingMillis) {
        newCache.put(key, value);
    }

    /**
     * Guava 无法读取旧实例的按 key/全局 TTL 配置，基准回退新配置的 TTL：
     * 同时配置写过期与访问过期取较小值，只配置其一时取该值，都未配置则不可知（-1）
     */
    @Override
    protected long bufferTtlBaselineMillis() {
        Duration writeTtl = cacheCamp.getNewConfig().getExpireAfterWrite();
        Duration accessTtl = cacheCamp.getNewConfig().getExpireAfterAccess();
        if (writeTtl != null && accessTtl != null) {
            return Math.min(writeTtl.toMillis(), accessTtl.toMillis());
        }
        if (writeTtl != null) {
            return writeTtl.toMillis();
        }
        if (accessTtl != null) {
            return accessTtl.toMillis();
        }
        return -1L;
    }

    @Override
    protected void putToNew(Object key, Object value) {
        newCache.put(key, value);
    }

    @Override
    protected void putAllToNew(Map<? extends Object, ? extends Object> map) {
        newCache.putAll(map);
    }

    @Override
    protected void invalidateNew(Object key) {
        newCache.invalidate(key);
    }

    @Override
    protected void invalidateAllNew(Iterable<?> keys) {
        newCache.invalidateAll(keys);
    }

    @Override
    protected void invalidateAllNew() {
        newCache.invalidateAll();
    }
}
