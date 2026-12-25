package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * INCREMENTAL：只收预热窗口内新写入的数据，不拷贝存量、不驱逐。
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
    protected void cleanExpired(AbstractCacheMirror mirror) {
        super.cleanExpired(mirror);
    }
}
