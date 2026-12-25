package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * NONE：不做任何同步，只替换实例，新缓存从空开始。
 * <p>
 * 四个步骤均无自身逻辑，全部交回父类（空实现），骨架跑完直接替换实例。
 *
 * @author chenkuan
 */
public class NoneSyncTemplate extends AbstractSyncTemplate {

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
        super.cleanExpired(mirror);
    }
}
