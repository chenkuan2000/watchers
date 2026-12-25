package com.chenkuan.watchers.copy.template;

import com.chenkuan.watchers.CacheSyncMode;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * 同步模板工厂：按模式持有模板实现，key 是模式，value 是模板。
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
}
