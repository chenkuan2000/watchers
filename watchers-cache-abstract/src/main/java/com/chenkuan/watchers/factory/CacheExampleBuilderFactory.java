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
        for (Map.Entry<Class<?>, Object> entry : EXAMPLE_BUILDER_MAP.entrySet()) {
            if (entry.getKey().isAssignableFrom(clazz)) {
                return entry.getValue();
            }
        }
        return null;
    }


}
