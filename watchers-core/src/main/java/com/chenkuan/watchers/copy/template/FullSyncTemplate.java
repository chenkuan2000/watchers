package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * FULL：存量 + 增量。先开双写再拷贝存量（putIfAbsent 不覆盖双写的新值），
 * 避免拷贝期间的写入丢失。拷贝重置写入时间（TTL 续期）。
 * 窗口为 0 时在预处理阶段退化为 SNAPSHOT。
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
    protected void finalizeSync(AbstractCacheMirror mirror) {
        super.finalizeSync(mirror);
    }
}
