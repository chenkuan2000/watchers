package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * REALTIME：全量 + 驱逐过期数据。
 * <p>
 * 双写、拷贝、等待三步与 FULL 一致，交回父类；仅驱逐是本模式自身的逻辑。
 * <p>
 * 不再维护，不推荐使用。
 *
 * @author chenkuan
 */
@Deprecated
public class RealtimeSyncTemplate extends FullSyncTemplate {

    @Override
    protected void startDualWrite(AbstractCacheMirror mirror) {
        super.startDualWrite(mirror);
    }

    @Override
    protected void copySnapshot(AbstractCacheMirror mirror) {
        super.copySnapshot(mirror);
    }

    @Override
    protected void awaitWindow(AbstractCacheMirror mirror) {
        super.awaitWindow(mirror);
    }

    @Override
    protected void cleanExpired(AbstractCacheMirror mirror) {
        mirror.cleanExpiredEntries();
    }
}
