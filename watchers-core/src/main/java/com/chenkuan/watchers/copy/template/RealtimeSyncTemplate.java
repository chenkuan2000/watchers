package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * REALTIME：临时缓冲 + 两次回放，拷贝与双写期间数据保持一致，全程不加锁。
 * <ol>
 *   <li>开捕获：业务写（含删除）落旧缓存的同时登记临时缓冲，不直写新实例；</li>
 *   <li>拷贝存量（Caffeine 3.x 迁移剩余 TTL）→ 首次回放（按停留时间算 TTL，过期即失效）
 *       → 交接三重写（旧 + 新 + 缓冲）；</li>
 *   <li>预热窗口内持续双写；</li>
 *   <li>收尾第二次回放：把窗口期缓冲增量补进新实例。</li>
 * </ol>
 * 不加锁：回放/清空/交接之间的并发窗口、同 key 乱序为设计如此的限制（README 有说明）。
 * 不做零窗口退化：窗口为 0 仍走完整流程，拷贝期靠临时缓冲保证一致。
 *
 * @author chenkuan
 */
public class RealtimeSyncTemplate extends AbstractSyncTemplate {

    @Override
    protected void startDualWrite(AbstractCacheMirror mirror) {
        mirror.startCapture();
    }

    @Override
    protected void copySnapshot(AbstractCacheMirror mirror) {
        mirror.copyEntries();
        mirror.flushBuffer();
        mirror.enableTripleWrite();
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
