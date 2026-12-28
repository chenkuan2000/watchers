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
 * @author chenkuan
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(EnableCacheWatchersRegistrar.class)
public @interface EnableCacheWatchers {
}
