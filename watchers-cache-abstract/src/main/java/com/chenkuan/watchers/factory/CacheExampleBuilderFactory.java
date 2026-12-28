package com.chenkuan.watchers.factory;


import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author chenkuan
 **/

public class CacheExampleBuilderFactory {

    private static final Map<Class<?>, Object> EXAMPLE_BUILDER_MAP = new ConcurrentHashMap<>();

    public static void register(Class<?> clazz, Object builder){
        EXAMPLE_BUILDER_MAP.put(clazz,builder);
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
