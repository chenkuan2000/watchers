package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * 同步模板：定义热替换的固定骨架，各模式由子类决定每一步做不做。
 * <p>
 * 骨架顺序固定为「开双写 → 拷贝存量 → 等预热窗口 → 驱逐过期」，四个钩子默认空实现。
 * <p>
 * 约定：每个模式实现类都<b>显式重写全部四个钩子</b>——有自身逻辑的直接实现，
 * 没有的调用 {@code super}。这样单看一个类就能确定该模式每一步的行为，
 * 不必回溯继承链，也避免父类改动时静默影响子类语义。
 * <p>
 * 收尾动作对所有模式一致，因此写在骨架里而不是钩子：
 * 摘除双写无论成败都要执行（否则旧代理会一直往新实例写），
 * 替换实例只在全部步骤成功后执行（失败时老缓存继续服务）。
 * <p>
 * 具体的缓存操作由 {@link AbstractCacheMirror} 提供（Caffeine / Guava 各自实现），
 * 模板只负责编排，不关心缓存类型。
 *
 * @author chenkuan
 */
public abstract class AbstractSyncTemplate {

    /**
     * 执行同步。骨架不可覆写，保证收尾语义对所有模式一致
     */
    public final void execute(AbstractCacheMirror mirror) {
        try {
            startDualWrite(mirror);
            copySnapshot(mirror);
            awaitWindow(mirror);
            cleanExpired(mirror);
        } finally {
            //无论成功失败都要摘掉双写
            mirror.stopDualWrite();
        }
        //全部步骤成功后才替换实例
        mirror.replaceCache();
    }

    /**
     * 开启双写：把旧实例的新写入同步到新实例。默认不开
     */
    protected void startDualWrite(AbstractCacheMirror mirror) {
    }

    /**
     * 拷贝存量：把旧实例当前的数据搬到新实例。默认不拷贝
     */
    protected void copySnapshot(AbstractCacheMirror mirror) {
    }

    /**
     * 等待预热窗口：窗口内保持双写，让新实例积累新写入的数据。默认不等待
     */
    protected void awaitWindow(AbstractCacheMirror mirror) {
    }

    /**
     * 驱逐过期数据。默认不驱逐
     */
    protected void cleanExpired(AbstractCacheMirror mirror) {
    }
}
