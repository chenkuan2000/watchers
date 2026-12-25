package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * SNAPSHOT：只拷贝当前时刻的存量数据，不双写、不等窗口、不驱逐。
 *
 * @author chenkuan
 */
public class SnapshotSyncTemplate extends AbstractSyncTemplate {

    @Override
    protected void startDualWrite(AbstractCacheMirror mirror) {
        super.startDualWrite(mirror);
    }

    @Override
    protected void copySnapshot(AbstractCacheMirror mirror) {
        mirror.copyEntries();
    }

    @Override
    protected void awaitWindow(AbstractCacheMirror mirror) {
        super.awaitWindow(mirror);
    }

    @Override
    protected void cleanExpired(AbstractCacheMirror mirror) {
        super.cleanExpired(mirror);
    }
}
