package com.chenkuan.watchers.copy.mirror;

import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheSyncMode;

import java.time.Duration;

/**
 * 镜像上下文：镜像工作所需的只读数据与两个对外回调。
 * <p>
 * 通用镜像与同步模板只依赖本接口，不依赖任务编排层的具体类型
 * （如 {@code CacheCamp} / {@code WatchersRegistrar}），
 * 由编排层实现本接口把数据与动作喂给镜像，保持抽象层不反向依赖实现层。
 *
 * @author chenkuan
 */
public interface MirrorContext {

    /**
     * 缓存名（监控注册与替换动作的定位依据）
     */
    String getCacheName();

    /**
     * 新缓存配置（缓冲回放取 TTL 基准等场景使用）
     */
    CacheConfig getNewConfig();

    /**
     * 实际生效的同步模式（预处理阶段已定稿，之后不再变化）
     */
    CacheSyncMode getMode();

    /**
     * 预热窗口时长
     */
    Duration getSyncWindow();

    /**
     * 旧缓存的 watchers 代理（双写注册、切换临界区都在它上面）
     */
    AbstractCacheProxy getOldProxy();

    /**
     * 旧缓存原始实例（拷贝存量的数据来源）
     */
    Object getOldCache();

    /**
     * 新缓存实例（双写与拷贝的落点，替换成功后成为生效实例）
     */
    Object getNewCache();

    /**
     * 执行缓存替换：摘双写 → 切实例 → 重建监控，由编排层保证在同一临界区内原子完成。
     * 镜像只在同步全部成功后调用
     */
    void replaceCache();
}
