package com.chenkuan.watchers.cache.aspect;

import com.chenkuan.watchers.Caffeine2CacheProxy;
import com.chenkuan.watchers.Caffeine3CacheProxy;
import com.chenkuan.watchers.Guava21CacheProxy;
import com.chenkuan.watchers.Guava23CacheProxy;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * @author chenkuan
 */


@Aspect
public class WatchAspect {

    private static final Logger log = LoggerFactory.getLogger(WatchAspect.class);

    @Pointcut("@annotation(com.chenkuan.watchers.cache.aspect.Watch)")
    public void pointCut() {
    }

    @Around("@annotation(watch)")
    public Object aroundWatchAnnotation(ProceedingJoinPoint joinPoint, Watch watch) throws Throwable {

        String beanName = watch.name();
        if (beanName.isEmpty()) {
            beanName = joinPoint.getSignature().getName();
        }

        Object bean = joinPoint.proceed();

        WatchersRegistrar.createWatchers(beanName, bean, bean.getClass());

        if (isGuavaCache(bean)) {
            return wrapGuavaCache(bean);
        }
        return wrapCaffeineCache(bean);
    }

    private boolean isGuavaCache(Object bean) {
        try {
            Class<?> guavaCacheClass = Class.forName("com.google.common.cache.Cache");
            return guavaCacheClass.isInstance(bean);
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private Object wrapGuavaCache(Object bean) {
        try {
            // Guava 23.0+ 特有类
            Class.forName("com.google.common.util.concurrent.FluentFuture");
            log.info("Guava 23.x");
            return new Guava23CacheProxy((com.google.common.cache.Cache<?, ?>) bean);
        } catch (ClassNotFoundException e) {
            try {
                Class.forName("com.google.common.cache.Cache");
                log.info("Guava 21.x");
                return new Guava21CacheProxy((com.google.common.cache.Cache<?, ?>) bean);
            } catch (ClassNotFoundException e2) {
                log.info("找不到指定的版本的Guava");
                return bean;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Object wrapCaffeineCache(Object bean) {
        try {
            // Caffeine 2.x 特有类
            Class.forName("com.github.benmanes.caffeine.base.UnsafeAccess");
            log.info("Caffeine 2.x");
            return new Caffeine2CacheProxy((com.github.benmanes.caffeine.cache.Cache<?, ?>) bean);
        } catch (ClassNotFoundException e1) {
            try {
                // Caffeine 3.x 特有类
                Class.forName("com.github.benmanes.caffeine.cache.Policy$FixedRefresh");
                log.info("Caffeine 3.x");
                return new Caffeine3CacheProxy((com.github.benmanes.caffeine.cache.Cache<?, ?>) bean);
            } catch (ClassNotFoundException e2) {
                log.info("找不到指定的版本的Caffeine");
                return bean;
            }
        }
    }

}
