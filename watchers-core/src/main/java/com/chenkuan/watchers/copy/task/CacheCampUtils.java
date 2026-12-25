package com.chenkuan.watchers.copy.task;

import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.AbstractCaffeineCacheProxy;
import com.chenkuan.watchers.AbstractGuavaCacheProxy;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;
import com.chenkuan.watchers.copy.mirror.CaffeineCacheMirror;
import com.chenkuan.watchers.copy.mirror.GuavaCacheMirror;

import java.time.Duration;
import java.util.Objects;

/**
 * {@link CacheCamp} 的操作工具：把「初始化实例、预处理模式、创建镜像」三件事收拢到一处。
 * <p>
 * 拆分的意义在于职责边界清晰：{@link CacheCamp} 只存数据，
 * 镜像只负责按模式执行同步，任务只负责生命周期与状态，
 * 三者都不再各自夹带一段准备逻辑。
 * <p>
 * 调用顺序固定为 {@link #init} → {@link #createMirror}：
 * 模式预处理依赖预热窗口，镜像创建依赖已初始化的缓存实例。
 *
 * @author chenkuan
 */
public final class CacheCampUtils {

    private CacheCampUtils() {
    }

    /**
     * 数据预处理：确定实际生效的同步模式，并懒创建同步所需的缓存实例。
     * <p>
     * 模式在这里一次性定稿（窗口为 0 则退化为固定模式），后续同步流程只按枚举参数执行，
     * 不再重复判断窗口；实例创建放在真正同步之前，避免中间过程篡改数据。
     *
     * @param cacheCamp 待初始化的缓存集中营
     */
    public static void init(CacheCamp cacheCamp) {
        Objects.requireNonNull(cacheCamp, "cacheCamp must not be null");

        //1. 预处理同步模式：没有双写窗口就退化为固定模式，之后不再变化
        cacheCamp.setMode(resolveMode(cacheCamp));

        //2. 懒创建实例，把所有缓存实例的操作放到同步之前
        WatchersRegistrar registrar = Objects.requireNonNull(
                cacheCamp.getWatchersRegistrar(), "watchersRegistrar must not be null");
        AbstractCacheProxy oldProxy = registrar.getCacheProxy(cacheCamp.getCacheName());
        cacheCamp.setOldProxy(oldProxy);
        cacheCamp.setNewCache(registrar.createCacheInstance(cacheCamp.getCacheName(), cacheCamp.getNewConfig()));
        cacheCamp.setOldCache(oldProxy.getExample());
    }

    /**
     * 按缓存实现类型创建镜像。镜像只是同步流程的载体，
     * 是否真的注册双写、是否拷贝数据，由生效模式的枚举参数决定。
     *
     * @param cacheCamp 已初始化的缓存集中营
     * @return 对应缓存实现的镜像
     */
    public static AbstractCacheMirror createMirror(CacheCamp cacheCamp) {
        Objects.requireNonNull(cacheCamp, "cacheCamp must not be null");
        AbstractCacheProxy oldProxy = cacheCamp.getOldProxy();
        if (oldProxy == null) {
            throw new IllegalStateException("cacheCamp is not initialized, call init() first: "
                    + cacheCamp.getCacheName());
        }
        if (oldProxy instanceof AbstractCaffeineCacheProxy) {
            return new CaffeineCacheMirror(cacheCamp);
        }
        if (oldProxy instanceof AbstractGuavaCacheProxy) {
            return new GuavaCacheMirror(cacheCamp);
        }
        throw new IllegalStateException("unsupported cache proxy type: " + oldProxy.getClass().getName());
    }

    /**
     * 解析实际生效的模式：窗口为 0（或 null/负数）时不存在双缓存并行期，
     * 由枚举自身给出退化目标（INCREMENTAL → NONE，FULL → SNAPSHOT）。
     */
    private static CacheSyncMode resolveMode(CacheCamp cacheCamp) {
        CacheSyncMode mode = Objects.requireNonNull(cacheCamp.getMode(), "sync mode must not be null");
        return mode.resolve(hasSyncWindow(cacheCamp.getSyncWindow()));
    }

    /**
     * 是否存在有效的预热窗口。null / 0 / 负数都视为无并行期
     */
    private static boolean hasSyncWindow(Duration syncWindow) {
        return syncWindow != null && !syncWindow.isZero() && !syncWindow.isNegative();
    }
}
