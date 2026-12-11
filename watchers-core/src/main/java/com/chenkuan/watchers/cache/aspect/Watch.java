package com.chenkuan.watchers.cache.aspect;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个 {@code @Bean} 方法产出的缓存实例需要被 watchers 纳管（代理包装 + 监控注册）。
 * <p>
 * 仅在启用 {@code @EnableCacheWatchers} 且 {@code watchers.enable} 不为 {@code false}
 * 时才会生效；未启用时该注解完全被忽略，缓存实例保持原样。
 *
 * @author chenkuan
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Watch {

    /**
     * 缓存名，缺省时取 {@code @Bean} 的名称，再缺省取方法名。
     */
    String name() default "";

}