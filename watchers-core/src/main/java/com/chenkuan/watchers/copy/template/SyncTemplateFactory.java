package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.copy.SyncModeSpec;
import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * 同步模板工厂：按模式持有模板实现，key 是模式，value 是模板。
 * <p>
 * 启动期（静态初始化）校验每个枚举模式的行为参数与模板实现的实际行为一致，
 * 不一致直接 fail-fast，避免「枚举说双写、模板没写」这类两套定义漂移。
 *
 * @author chenkuan
 */
public final class SyncTemplateFactory {

    private static final Map<CacheSyncMode, AbstractSyncTemplate> TEMPLATES =
            new EnumMap<>(CacheSyncMode.class);

    static {
        TEMPLATES.put(CacheSyncMode.NONE, new NoneSyncTemplate());
        TEMPLATES.put(CacheSyncMode.SNAPSHOT, new SnapshotSyncTemplate());
        TEMPLATES.put(CacheSyncMode.INCREMENTAL, new IncrementalSyncTemplate());
        TEMPLATES.put(CacheSyncMode.FULL, new FullSyncTemplate());
        TEMPLATES.put(CacheSyncMode.REALTIME, new RealtimeSyncTemplate());
        TEMPLATES.put(CacheSyncMode.REALTIME_CONSISTENT, new RealtimeConsistentSyncTemplate());
        validateBehaviorConsistency();
    }

    private SyncTemplateFactory() {
    }

    /**
     * 取出模式对应的模板实现
     *
     * @param mode 已定稿的同步模式
     * @return 模板实现
     */
    public static AbstractSyncTemplate get(CacheSyncMode mode) {
        Objects.requireNonNull(mode, "sync mode must not be null");
        AbstractSyncTemplate template = TEMPLATES.get(mode);
        if (template == null) {
            throw new IllegalStateException("unsupported sync mode: " + mode);
        }
        return template;
    }

    /**
     * 校验枚举行为参数与模板实际行为一致。每个模式用一个只记录调用的探针镜像跑一遍模板骨架，
     * 比对枚举声明的行为参数与实际调用是否一致，不一致抛出 {@link IllegalStateException}。
     * <p>
     * REALTIME 系列的「双写」表现为捕获 + 三重写 + 两次回放（首刷 + 收尾二刷），
     * 一并校验，防止模板漏掉回放步骤导致窗口期数据丢失。
     */
    private static void validateBehaviorConsistency() {
        for (CacheSyncMode mode : CacheSyncMode.values()) {
            AbstractSyncTemplate template = TEMPLATES.get(mode);
            if (template == null) {
                throw new IllegalStateException("missing sync template for mode: " + mode);
            }
            ProbeMirror probe = new ProbeMirror(mode);
            template.execute(probe);
            SyncModeSpec spec = SyncModeSpec.of(mode);
            check(mode, "dualWrite", spec.isNeedDualWrite(), probe.dualWrite || probe.capture);
            check(mode, "copySnapshot", spec.isNeedCopySnapshot(), probe.copySnapshot);
            check(mode, "awaitWindow", spec.isNeedAwaitWindow(), probe.awaitWindow);
            check(mode, "exclusiveCopy", spec.isExclusiveCopy(), probe.exclusiveCopy);
            //捕获式双写（REALTIME 系列）必须交接三重写并回放两次
            if (probe.capture) {
                if (!probe.tripleWrite || probe.flushCount != 2) {
                    throw new IllegalStateException("sync mode [" + mode + "] captures writes but its template "
                            + "does not hand over to triple write with two flushes (tripleWrite="
                            + probe.tripleWrite + ", flushCount=" + probe.flushCount + ")");
                }
            } else if (probe.flushCount != 0 || probe.tripleWrite) {
                throw new IllegalStateException("sync mode [" + mode + "] does not capture writes "
                        + "but its template uses buffer flush / triple write");
            }
            //「保留 TTL」由镜像侧按枚举参数执行，无模板步骤，只有需要拷贝存量的模式才可能有意义
            if (!spec.isNeedCopySnapshot() && spec.isPreserveTtl()) {
                throw new IllegalStateException("sync mode [" + mode + "] declares preserveTtl=true "
                        + "but does not copy snapshot");
            }
            if (spec.isExclusiveCopy() && !spec.isNeedCopySnapshot()) {
                throw new IllegalStateException("sync mode [" + mode + "] declares exclusiveCopy=true "
                        + "but does not copy snapshot");
            }
        }
    }

    private static void check(CacheSyncMode mode, String step, boolean declared, boolean actual) {
        if (declared != actual) {
            throw new IllegalStateException("sync mode [" + mode + "] declares " + step + "=" + declared
                    + " but its template performs " + step + "=" + actual);
        }
    }
}
