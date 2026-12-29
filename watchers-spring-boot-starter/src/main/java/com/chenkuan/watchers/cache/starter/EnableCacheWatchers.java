package com.chenkuan.watchers.cache.starter;

import com.chenkuan.watchers.cache.starter.EnableCacheWatchersRegistrar;
import org.springframework.context.annotation.Import;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 加上该注解后，watchers启动
 * <p>
 * 三个属性为客户端分项开关的缺省值；使用方可额外提供
 * {@code WatchersConfig} Bean 在运行期覆盖（Bean 优先级更高）。
 *
 * @author chenkuan
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(EnableCacheWatchersRegistrar.class)
public @interface EnableCacheWatchers {

    boolean watchersCacheEnable() default true;

    boolean watchersDashboardEnable() default true;

    boolean watchersItselfEnable() default true;
}
