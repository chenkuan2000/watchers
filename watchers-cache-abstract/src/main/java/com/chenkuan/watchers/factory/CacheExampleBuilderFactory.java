package com.chenkuan.watchers.factory;


import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 缓存实例构建器注册表：代理类型（抽象代理类）→ 构建器。
 * <p>
 * 生命周期：JVM 级静态状态；{@link #register(Class, Object)} 按 key 幂等覆盖；
 * {@link #unregister(Class, Object)} 带 owner 校验，只移除与入参同一实例的注册项，
 * 供容器关闭或测试清理使用。
 *
 * @author chenkuan
 **/
public class CacheExampleBuilderFactory {

    private static final Map<Class<?>, Object> EXAMPLE_BUILDER_MAP = new ConcurrentHashMap<>();

    public static void register(Class<?> clazz, Object builder) {
        EXAMPLE_BUILDER_MAP.put(clazz, builder);
    }

    /**
     * 注销（带 owner 校验）：仅当当前注册项与 {@code builder} 是同一实例时才移除
     */
    public static void unregister(Class<?> clazz, Object builder) {
        if (clazz == null || builder == null) {
            return;
        }
        EXAMPLE_BUILDER_MAP.remove(clazz, builder);
    }

    /**
     * 清空注册表（仅测试或容器完全关闭时使用）
     */
    public static void clear() {
        EXAMPLE_BUILDER_MAP.clear();
    }

    public static Object get(Class<?> clazz) {
        //沿类层级自下而上：精确匹配优先，其次最近的父类注册项，
        //避免多个注册项同时可赋值时命中顺序不确定
        for (Class<?> c = clazz; c != null && c != Object.class; c = c.getSuperclass()) {
            Object builder = EXAMPLE_BUILDER_MAP.get(c);
            if (builder != null) {
                return builder;
            }
        }
        //父类链未命中再按可赋值匹配兜底（注册 key 可能是接口）
        for (Map.Entry<Class<?>, Object> entry : EXAMPLE_BUILDER_MAP.entrySet()) {
            if (entry.getKey().isAssignableFrom(clazz)) {
                return entry.getValue();
            }
        }
        return null;
    }


}
