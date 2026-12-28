package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * INCREMENTAL：不同步存量，只在预热窗口内保持双写。
 * <p>
 * 不做零窗口退化：窗口为 0 时按同一流程跑一遍——开双写 → 不等待 → 收尾切换，
 * 保持所有模式执行路径的连贯性。
 *
 * @author chenkuan
 */
public class IncrementalSyncTemplate extends AbstractSyncTemplate {

    @Override
    protected void startDualWrite(AbstractCacheMirror mirror) {
        mirror.startDualWrite();
    }

    @Override
    protected void copySnapshot(AbstractCacheMirror mirror) {
        super.copySnapshot(mirror);
    }

    @Override
    protected void awaitWindow(AbstractCacheMirror mirror) {
        mirror.awaitSyncWindow();
    }

    @Override
    protected void finalizeSync(AbstractCacheMirror mirror) {
        super.finalizeSync(mirror);
    }
}
