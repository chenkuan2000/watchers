package com.chenkuan.watchers.factory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author chenkuan
 */

public class WatchersBuilderFactory {

    private static final Map<Class<?>, Object> CREATOR_MAP = new ConcurrentHashMap<>();

    public static void register(Class<?> clazz, Object creator){
        CREATOR_MAP.put(clazz,creator);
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
