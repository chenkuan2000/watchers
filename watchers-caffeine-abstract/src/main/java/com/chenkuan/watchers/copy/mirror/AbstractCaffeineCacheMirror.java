package com.chenkuan.watchers.copy.mirror;

import com.chenkuan.watchers.copy.SyncModeSpec;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Policy;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

/**
 * Caffeine 缓存同步镜像的公共层：持有新旧实例，提供与版本无关的拷贝骨架与写原语。
 * <p>
 * 版本差异（是否迁移剩余 TTL、如何读取固定过期策略）由子类实现：
 * <ul>
 *   <li>{@code Caffeine2CacheMirror}（watchers-caffeine2）：不迁移 TTL，
 *       拷贝与回放都按新实例完整 TTL 计时（2.x 设计决策）；</li>
 *   <li>{@code Caffeine3CacheMirror}（watchers-caffeine3）：直接使用 3.x 的
 *       {@code Policy.FixedExpiration} 读取写/访问过期的剩余时间并迁移，
 *       写、更新、读取三类事件对 TTL 的影响都计入。</li>
 * </ul>
 * 本层编译期链接 2.x API，只使用两版本二进制签名一致的方法
 * （{@code asMap/put/putAll/invalidate/invalidateAll}、
 * {@code Policy.VarExpiration#setExpiresAfter/getExpiresAfter}）；
 * 固定过期策略的 {@code ageOf/getExpiresAfter} 两版本返回类型不兼容，
 * 收敛到 3.x 子类直接调用，2.x 子类不读取。
 *
 * @author chenkuan
 */
public abstract class AbstractCaffeineCacheMirror extends AbstractCacheMirror {

    //这是真实的缓存实例，不要乱动，非镜像
    protected final Cache<Object, Object> oldCache;

    protected final Cache<Object, Object> newCache;

    @SuppressWarnings("unchecked")
    protected AbstractCaffeineCacheMirror(MirrorContext cacheCamp) {
        super(cacheCamp);
        this.oldCache = (Cache<Object, Object>) cacheCamp.getOldCache();
        this.newCache = (Cache<Object, Object>) cacheCamp.getNewCache();
    }

    /**
     * 拷贝旧实例存量到新实例（遍历活视图，不是原子快照）。
     * <p>
     * 一律使用 putIfAbsent（不覆盖语义）：FULL 双写先于拷贝开启，双写已写入的新值优先；
     * 其余拷贝模式下新实例为空（REALTIME 系列拷贝期业务写只进临时缓冲），putIfAbsent 等同 put，
     * 统一处理避免依赖「新实例为空」的隐含前提。
     * <p>
     * 保留 TTL 的模式（{@code isPreserveTtl}）且新实例具备按 key TTL 能力时，
     * 逐 key 调 {@link #carryOverRemainingTtl(Object)} 搬运剩余存活时间；
     * 无此能力的版本（2.x）按新实例完整 TTL 计时，由子类决定是否告警。
     */
    @Override
    public void copyEntries() {
        ConcurrentMap<Object, Object> liveView = oldCache.asMap();
        ConcurrentMap<Object, Object> target = newCache.asMap();

        boolean preserveTtl = SyncModeSpec.of(getMode()).isPreserveTtl();
        boolean perKeyTtl = preserveTtl && hasPerKeyTtl(newCache);
        onCopyStart(preserveTtl, perKeyTtl);
        for (Map.Entry<Object, Object> entry : liveView.entrySet()) {
            Object key = entry.getKey();
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            //双写已写入的新值优先，拷贝的旧值不得覆盖
            boolean written = target.putIfAbsent(key, value) == null;
            if (written && perKeyTtl) {
                carryOverRemainingTtl(key);
            }
        }
    }

    /**
     * 拷贝开始时的版本钩子：2.x 在需要保留 TTL 却无按 key 能力时告警一次，3.x 无动作
     *
     * @param preserveTtl 生效模式是否要求保留 TTL
     * @param perKeyTtl   新实例是否实际具备按 key TTL 能力
     */
    protected void onCopyStart(boolean preserveTtl, boolean perKeyTtl) {
    }

    /**
     * 新实例是否具备按 key TTL 能力（以 Expiry 构建时 expireVariably 可用）。
     * 两版本的 {@code expireVariably()} 二进制签名一致，可直接调用
     */
    protected static boolean hasPerKeyTtl(Cache<Object, Object> cache) {
        return cache.policy().expireVariably().isPresent();
    }

    /**
     * 把旧实例中 key 的剩余存活时间搬到新实例（仅新实例具备按 key TTL 能力时调用）。
     * 旧实例已到期或剩余为 0 的条目直接从新实例移除；
     * 旧实例 TTL 不可知（无预期策略）时保持新实例自身策略计时（已知边界）
     */
    protected void carryOverRemainingTtl(Object key) {
        Long remaining = remainingTtlOfOld(key);
        if (remaining == null) {
            return;
        }
        if (remaining <= 0) {
            newCache.invalidate(key);
            return;
        }
        setNewTtl(key, remaining);
    }

    /**
     * 旧实例 key 的剩余存活时间（毫秒）；不可知返回 null。
     * 版本差异（固定策略的读取方式、是否读取）由子类实现
     */
    protected abstract Long remainingTtlOfOld(Object key);

    /**
     * 按剩余 TTL 写入新实例。新实例具备按 key 能力（3.x Expiry 构建）时精确设置；
     * 无能力时普通写入按新实例完整 TTL 计时。
     * 不用 {@code VarExpiration.put(K,V,long,TimeUnit)}：2.x 返回 void、3.x 返回 V，
     * 二进制签名不兼容；先普通写入再 setExpiresAfter（两版本签名一致）
     */
    @Override
    protected void putToNewWithTtl(Object key, Object value, long remainingMillis) {
        newCache.put(key, value);
        setNewTtl(key, remainingMillis);
    }

    /**
     * 给新实例的 key 设置剩余 TTL；新实例无按 key 能力时不做任何事（按完整 TTL 计时）
     */
    protected void setNewTtl(Object key, long remainingMillis) {
        Optional<Policy.VarExpiration<Object, Object>> variable = newCache.policy().expireVariably();
        if (variable.isPresent()) {
            variable.get().setExpiresAfter(key, remainingMillis, TimeUnit.MILLISECONDS);
        }
    }

    /**
     * TTL 基准回退链的最后一环：新配置同时存在写过期与访问过期时取两者较小值
     * （与 Caffeine 实际生效的过期时长一致），只配置其一时取该值，都未配置返回 -1（不可知）。
     * 旧实例自身的 TTL 能否读取由子类决定（3.x 可读固定策略配置，2.x 不读）
     */
    protected long newConfigTtlBaselineMillis() {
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
