package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * REALTIME_CONSISTENT：临时缓冲 + 两次回放，且在「拷贝存量 + 首次回放 + 三重写交接」
 * 阶段持有代理的切换写锁，与业务写互斥，消除该阶段的并发乱序。
 * <ol>
 *   <li>开捕获：业务写（含删除）落旧缓存的同时登记临时缓冲，不直写新实例；</li>
 *   <li>持切换写锁执行：拷贝存量（Caffeine 3.x 迁移剩余 TTL）→ 首次回放
 *       （按停留时间算 TTL，过期即失效）→ 交接三重写（旧 + 新 + 缓冲）；</li>
 *   <li>预热窗口内持续三重写（不持锁，否则整个预热期业务写被冻结）；</li>
 *   <li>收尾第二次回放：把窗口期缓冲增量补进新实例。</li>
 * </ol>
 * 不做额外的过期驱逐：靠 TTL 对齐让新旧实例自然同步过期
 * （Caffeine 3.x 拷贝时按 key 迁移剩余 TTL；2.x 与 Guava 不迁移，按新缓存 TTL 计时）。
 * 不做零窗口退化：窗口为 0 仍走完整流程，拷贝期靠临时缓冲保证一致。
 *
 * @author chenkuan
 */
public class RealtimeConsistentSyncTemplate extends AbstractSyncTemplate {

    @Override
    protected void startDualWrite(AbstractCacheMirror mirror) {
        mirror.startCapture();
    }

    /**
     * 拷贝、首次回放与三重写交接整体放入切换写锁临界区，
     * 与所有业务写互斥，消除该阶段的并发乱序
     */
    @Override
    protected void copySnapshot(AbstractCacheMirror mirror) {
        mirror.runExclusiveCopy(() -> {
            mirror.copyEntries();
            mirror.flushBuffer();
            mirror.enableTripleWrite();
        });
    }

    @Override
    protected void awaitWindow(AbstractCacheMirror mirror) {
        mirror.awaitSyncWindow();
    }

    @Override
    protected void finalizeSync(AbstractCacheMirror mirror) {
        mirror.flushBuffer();
    }
}
