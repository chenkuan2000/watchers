package com.chenkuan.watchers.copy.mirror;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Caffeine 2.x 缓存同步镜像。
 * <p>
 * <b>TTL 设计决策：2.x 不迁移 TTL</b>。拷贝与缓冲回放都按新实例完整 TTL 计时
 * （写入时间被重置），过期条目由新实例自身的 TTL 策略自然淘汰；
 * 需要保留 TTL 的模式在 2.x 上告警一次后按此边界执行。
 * <p>
 * 因此本类不读取旧实例的按 key 剩余时间（{@link #remainingTtlOfOld} 恒为 null），
 * 缓冲回放的 TTL 基准也不读旧实例策略，直接回退新配置 TTL。
 * <p>
 * 工厂注册由 {@code Caffeine2CacheMirrorRegistrar} 承担（镜像与任务一一对应，不做单例 Bean）。
 *
 * @author chenkuan
 */
public class Caffeine2CacheMirror extends AbstractCaffeineCacheMirror {

    private static final Logger log = LoggerFactory.getLogger(Caffeine2CacheMirror.class);

    private static volatile boolean ttlUnavailableLogged = false;

    public Caffeine2CacheMirror(MirrorContext cacheCamp) {
        super(cacheCamp);
    }

    /**
     * 需要保留 TTL 但 2.x 无按 key 能力：告警一次（JVM 级），之后按新实例完整 TTL 计时
     */
    @Override
    protected void onCopyStart(boolean preserveTtl, boolean perKeyTtl) {
        if (preserveTtl && !perKeyTtl && !ttlUnavailableLogged) {
            ttlUnavailableLogged = true;
            log.warn("Caffeine 2.x cannot preserve per-key remaining TTL; "
                    + "copied entries are timed by the new cache's full TTL");
        }
    }

    /**
     * 2.x 不迁移 TTL：不读取旧实例剩余存活时间
     */
    @Override
    protected Long remainingTtlOfOld(Object key) {
        return null;
    }

    /**
     * 缓冲回放基准：2.x 不读旧实例策略，直接回退新配置 TTL（写过期优先，其次访问过期）
     */
    @Override
    protected long bufferTtlBaselineMillis() {
        return newConfigTtlBaselineMillis();
    }
}
