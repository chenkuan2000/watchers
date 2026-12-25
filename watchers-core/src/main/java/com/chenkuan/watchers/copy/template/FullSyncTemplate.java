package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * FULL：存量 + 增量。先开双写再拷贝存量，避免拷贝期间的写入丢失；不驱逐。
 *
 * @author chenkuan
 */
public class FullSyncTemplate extends AbstractSyncTemplate {

    @Override
    protected void startDualWrite(AbstractCacheMirror mirror) {
        mirror.startDualWrite();
    }

    @Override
    protected void copySnapshot(AbstractCacheMirror mirror) {
        mirror.copyEntries();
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
