package com.chenkuan.watchers.copy.task;

import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;
import com.chenkuan.watchers.factory.CacheMirrorFactory;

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
        //保留 TTL 的模式要求新实例具备按 key TTL 能力（Caffeine 3.x 以 Expiry 构建；2.x/Guava 回退普通构建）
        cacheCamp.setNewCache(registrar.createCacheInstance(
                cacheCamp.getCacheName(), cacheCamp.getNewConfig(), cacheCamp.getMode().isPreserveTtl()));
        cacheCamp.setOldCache(oldProxy.getExample());
    }

    /**
     * 按运行时代理类型从镜像工厂创建镜像。镜像只是同步流程的载体，
     * 是否真的注册双写、是否拷贝数据，由生效模式的枚举参数决定。
     * <p>
     * 具体镜像类由各版本模块注册到 {@link CacheMirrorFactory}，
     * 本层不编译期依赖任何版本模块。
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
        return CacheMirrorFactory.create(oldProxy, cacheCamp);
    }

    /**
     * 该同步任务是否需要进入线程池执行。
     * <p>
     * 只有「拷贝存量」与「等待预热窗口」是耗时步骤，需要入池；
     * 其余情况（NONE 或零窗口退化后的纯切换）没有耗时操作，可在调用线程直接完成。
     */
    public static boolean requiresPool(CacheCamp cacheCamp) {
        Objects.requireNonNull(cacheCamp, "cacheCamp must not be null");
        CacheSyncMode resolved = resolveMode(cacheCamp);
        return resolved.isNeedCopySnapshot() || hasSyncWindow(cacheCamp.getSyncWindow());
    }

    /**
     * 解析实际生效的模式：窗口为 0（或 null/负数）时仅 FULL 退化为 SNAPSHOT；
     * 其余模式不退化，按同一流程执行（INCREMENTAL 开双写后立即收尾，
     * REALTIME 系列靠临时缓冲保证拷贝期一致）。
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
