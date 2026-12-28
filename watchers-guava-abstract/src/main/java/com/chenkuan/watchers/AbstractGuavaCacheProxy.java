package com.chenkuan.watchers;


import com.google.common.cache.Cache;

/**
 * @author chenkuan
 */


public abstract class AbstractGuavaCacheProxy extends AbstractCacheProxy implements Cache<Object, Object> {

    @Override
    public String cacheType() {
        return "guava";
    }

    /**
     * Guava 无公开查询统计开关的 API，读 LocalCache 内部 recordStats 字段。
     * 21.x 与 23.x 字段位置一致，在抽象层实现一次即可；无法探测返回 null（构建器按默认开启处理）
     */
    @Override
    public Boolean isRecordingStats() {
        try {
            for (Class<?> c = getExample().getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                try {
                    java.lang.reflect.Field field = c.getDeclaredField("recordStats");
                    field.setAccessible(true);
                    return field.getBoolean(getExample());
                } catch (NoSuchFieldException ignored) {
                    //继续向父类找
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            //无法探测，交给构建器默认值
        }
        return null;
    }
}
