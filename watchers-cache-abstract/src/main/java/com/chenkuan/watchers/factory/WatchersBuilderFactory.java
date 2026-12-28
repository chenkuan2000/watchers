package com.chenkuan.watchers.factory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WatchersBuilder 注册表：类型（缓存实现接口/父类）→ watchers 构建器。
 * <p>
 * 生命周期：JVM 级静态状态；{@link #register(Class, Object)} 按 key 幂等覆盖；
 * {@link #unregister(Class, Object)} 带 owner 校验，只移除与入参同一实例的注册项，
 * 供容器关闭或测试清理使用。
 *
 * @author chenkuan
 */
public class WatchersBuilderFactory {

    private static final Map<Class<?>, Object> CREATOR_MAP = new ConcurrentHashMap<>();

    public static void register(Class<?> clazz, Object creator) {
        CREATOR_MAP.put(clazz, creator);
    }

    /**
     * 注销（带 owner 校验）：仅当当前注册项与 {@code creator} 是同一实例时才移除
     */
    public static void unregister(Class<?> clazz, Object creator) {
        if (clazz == null || creator == null) {
            return;
        }
        CREATOR_MAP.remove(clazz, creator);
    }

    /**
     * 清空注册表（仅测试或容器完全关闭时使用）
     */
    public static void clear() {
        CREATOR_MAP.clear();
    }

    public static Object get(Class<?> clazz) {
        //沿类层级自下而上：精确匹配优先，其次最近的父类注册项，
        //避免多个注册项同时可赋值时命中顺序不确定
        for (Class<?> c = clazz; c != null && c != Object.class; c = c.getSuperclass()) {
            Object creator = CREATOR_MAP.get(c);
            if (creator != null) {
                return creator;
            }
        }
        //父类链未命中再按可赋值匹配兜底：注册 key 可能是缓存接口
        //（如 Caffeine/Guava 的 Cache），代理类通过 implements 满足
        for (Map.Entry<Class<?>, Object> entry : CREATOR_MAP.entrySet()) {
            if (entry.getKey().isAssignableFrom(clazz)) {
                return entry.getValue();
            }
        }
        return null;
    }

}
