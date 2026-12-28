package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

/**
 * REALTIME_CONSISTENT：临时缓冲 + 两次回放，且在「拷贝存量 + 首次回放 + 三重写交接」
 * 阶段持有代理的切换写锁，与业务写互斥，消除该阶段的并发乱序。
 * <p>
 * <b>命名说明</b>：CONSISTENT 只覆盖关键交接阶段，<b>不是端到端强一致</b>；
 * 预热窗口等待与收尾第二次回放不持锁，最终一致。
 * <ol>
 *   <li>开捕获：业务写（含删除）落旧缓存的同时登记临时缓冲，不直写新实例；</li>
 *   <li>持切换写锁执行：拷贝存量（Caffeine 3.x 迁移剩余 TTL）→ 首次回放
 *       （按停留时间算 TTL，过期即失效）→ 交接三重写（旧 + 新 + 缓冲）；</li>
 *   <li>预热窗口内持续三重写（不持锁，否则整个预热期业务写被冻结）；</li>
 *   <li>收尾第二次回放：把窗口期缓冲增量补进新实例（不持锁）。</li>
 * </ol>
 * 保证：交接阶段无并发乱序；失败时旧缓存继续服务（摘双写、丢弃新实例与缓冲），不存在半切换状态。
 * 不保证：窗口期同 key 写入顺序、收尾回放与业务直写的顺序、短 TTL 条目在缓冲内的存活精度。
 * <p>
 * 不做额外的过期驱逐：靠 TTL 对齐让新旧实例自然同步过期
 * （Caffeine 3.x 拷贝时按 key 迁移剩余 TTL；2.x 与 Guava 不迁移，按新缓存 TTL 计时）。
 * 不做零窗口退化：窗口为 0 仍走完整流程，拷贝期靠临时缓冲保证一致。
 *
 * @author chenkuan
 */
public class RealtimeConsistentSyncTemplate extends AbstractSyncTemplate {

    @Override
    protected void startDualWrite(AbstractCacheMirror mirror) {
        mirror.startCapture();
    }

    /**
     * 拷贝、首次回放与三重写交接整体放入切换写锁临界区，
     * 与所有业务写互斥，消除该阶段的并发乱序
     */
    @Override
    protected void copySnapshot(AbstractCacheMirror mirror) {
        mirror.runExclusiveCopy(() -> {
            mirror.copyEntries();
            mirror.flushBuffer();
            mirror.enableTripleWrite();
        });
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
