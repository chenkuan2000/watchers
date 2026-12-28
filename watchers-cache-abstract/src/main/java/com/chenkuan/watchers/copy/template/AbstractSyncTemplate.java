package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * 同步模板：定义热替换的固定骨架，各模式由子类决定每一步做不做。
 * <p>
 * 骨架顺序固定为「开双写/捕获 → 拷贝存量 → 等预热窗口 → 收尾回放」，四个钩子默认空实现。
 * <p>
 * 约定：每个模式实现类都<b>显式重写全部四个钩子</b>——有自身逻辑的直接实现，
 * 没有的调用 {@code super}。这样单看一个类就能确定该模式每一步的行为，
 * 不必回溯继承链，也避免父类改动时静默影响子类语义。
 * <p>
 * 收尾动作对所有模式一致，因此写在骨架里而不是钩子：
 * 摘除双写无论成败都要执行（否则旧代理会一直往新实例写），
 * 替换实例只在全部步骤成功后执行（失败时老缓存继续服务），
 * 临时缓冲无论成败都丢弃（避免长期持有业务 value）。
 * <p>
 * 具体的缓存操作由 {@link AbstractCacheMirror} 提供（Caffeine / Guava 各版本模块实现），
 * 模板只负责编排，不关心缓存类型。骨架与缓存实现无关，故与镜像同放抽象层；
 * 6 个模式子类与模板工厂在实现层（watchers-core）。
 *
 * @author chenkuan
 */
public abstract class AbstractSyncTemplate {

    /**
     * 执行同步。骨架不可覆写，保证收尾语义对所有模式一致。
     * <p>
     * 成功路径不在这里摘双写：摘双写、切实例、重建监控由
     * {@code replaceCache → switchAtomically} 在同一个切换临界区内原子完成，
     * 消除「摘双写后、切换前」的丢写窗口。失败路径在 catch 里摘双写并丢弃缓冲，
     * 老缓存继续服务。
     */
    public final void execute(AbstractCacheMirror mirror) {
        try {
            try {
                startDualWrite(mirror);
                copySnapshot(mirror);
                awaitWindow(mirror);
                finalizeSync(mirror);
            } catch (RuntimeException | Error e) {
                //失败必须摘掉双写并丢弃缓冲，否则旧代理一直往新实例写
                mirror.stopDualWrite();
                throw e;
            }
            //全部步骤成功后才替换实例（临界区内含摘双写）
            mirror.replaceCache();
        } finally {
            mirror.discardBuffer();
        }
    }

    /**
     * 开启双写/捕获：把旧实例的新写入同步到新实例或临时缓冲。默认不开
     */
    protected void startDualWrite(AbstractCacheMirror mirror) {
    }

    /**
     * 拷贝存量：把旧实例当前的数据搬到新实例（REALTIME 系列含首次回放与三重写交接）。默认不拷贝
     */
    protected void copySnapshot(AbstractCacheMirror mirror) {
    }

    /**
     * 等待预热窗口：窗口内保持双写，让新实例积累新写入的数据。默认不等待
     */
    protected void awaitWindow(AbstractCacheMirror mirror) {
    }

    /**
     * 收尾回放：窗口结束后把临时缓冲的最终增量补进新实例（REALTIME 系列）。默认无动作
     */
    protected void finalizeSync(AbstractCacheMirror mirror) {
    }
}
