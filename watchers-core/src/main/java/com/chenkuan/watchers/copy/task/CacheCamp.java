package com.chenkuan.watchers.copy.task;

import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.copy.mirror.MirrorContext;
import lombok.Data;

import java.time.Duration;

/**
 * 缓存集中营：同步相关参数与运行时实例统一存放，便于管理与回溯。
 * <p>
 * 这里只存数据，不做任何动作：初始化、模式预处理、镜像创建统一由
 * {@link CacheCampUtils} 负责，避免数据载体自身夹带流程逻辑。
 * <p>
 * 实现抽象层的 {@link MirrorContext}：镜像只通过该接口读取数据与触发替换，
 * 不依赖本类与 {@link WatchersRegistrar} 等编排层类型。
 *
 * @author kuan
 */
@Data
public class CacheCamp implements MirrorContext {

    private final String cacheName;
    private final CacheConfig newConfig;
    private final Duration syncWindow;
    private final WatchersRegistrar watchersRegistrar;

    /**
     * 实际生效的同步模式。提交时是调用方指定的模式，
     * 预处理阶段按预热窗口退化后回写，之后不再变化
     */
    private CacheSyncMode mode;

    private AbstractCacheProxy oldProxy;
    private Object oldCache;
    private Object newCache;

    public CacheCamp(String cacheName, CacheConfig newConfig, CacheSyncMode mode,
                     Duration syncWindow, WatchersRegistrar watchersRegistrar) {
        this.cacheName = cacheName;
        this.newConfig = newConfig;
        this.mode = mode;
        this.syncWindow = syncWindow;
        this.watchersRegistrar = watchersRegistrar;
    }

    /**
     * 替换回调：委托注册器在代理的切换临界区内完成「摘双写 → 切实例 → 重建监控」
     */
    @Override
    public void replaceCache() {
        watchersRegistrar.replaceCache(cacheName, newConfig, newCache);
    }
}
