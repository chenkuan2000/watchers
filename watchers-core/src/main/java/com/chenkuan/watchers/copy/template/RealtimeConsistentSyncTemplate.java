package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * REALTIME_CONSISTENT：原意是以重量级锁和串行化保证新老数据完全一致。
 * <p>
 * 废弃，几乎无法维护，并发/性能/准确度/TTL 判断均无解：
 * <ol>
 *   <li>TTL 无法拷贝，堆顶即将过期的 key 无法处理</li>
 *   <li>老 key 被删、新 key 写入的并发问题无法解决；加锁串行化已尝试，
 *       性能暴跌，吞吐不到原来的十分之一</li>
 * </ol>
 * 当前四个步骤均与 REALTIME 一致，全部交回父类，仅保留兼容。
 *
 * @author chenkuan
 */
@Deprecated
public class RealtimeConsistentSyncTemplate extends RealtimeSyncTemplate {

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
