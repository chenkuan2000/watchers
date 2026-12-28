package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * SNAPSHOT：只拷贝当前时刻的存量数据，不双写、不等窗口。
 * 拷贝时尽量迁移剩余 TTL（Caffeine 3.x 按 key 迁移；2.x / Guava 按新缓存完整 TTL）。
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
    protected void finalizeSync(AbstractCacheMirror mirror) {
        super.finalizeSync(mirror);
    }
}
