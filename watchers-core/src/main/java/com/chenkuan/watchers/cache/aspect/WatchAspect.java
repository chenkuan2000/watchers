package com.chenkuan.watchers.cache.aspect;

import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.Caffeine2CacheProxy;
import com.chenkuan.watchers.Caffeine3CacheProxy;
import com.chenkuan.watchers.Guava21CacheProxy;
import com.chenkuan.watchers.Guava23CacheProxy;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.AnnotationUtils;

import java.lang.reflect.Method;


/**
 * @author chenkuan
 */


@Aspect
public class WatchAspect {

    private static final Logger log = LoggerFactory.getLogger(WatchAspect.class);

    private static volatile Boolean caffeine3Present;
    private static volatile Boolean guava23Present;

    @Pointcut("@annotation(com.chenkuan.watchers.cache.aspect.Watch)")
    public void pointCut() {
    }

    @Around("@annotation(watch)")
    public Object aroundWatchAnnotation(ProceedingJoinPoint joinPoint, Watch watch) throws Throwable {
        Object bean = joinPoint.proceed();
        if (bean == null) {
            return null;
        }

        String beanName = resolveBeanName(joinPoint, watch);
        Object proxy = wrapCache(bean);
        if (!(proxy instanceof AbstractCacheProxy)) {
            throw new IllegalStateException("unable to wrap cache bean as watchers proxy, beanName=" + beanName
                    + ", type=" + bean.getClass().getName());
        }

        // 注册代理实例，保证监控/热替换与 Spring 容器中的 bean 是同一引用
        WatchersRegistrar.createWatchers(beanName, proxy, bean.getClass());
        return proxy;
    }

    private String resolveBeanName(ProceedingJoinPoint joinPoint, Watch watch) {
        if (watch.name() != null && !watch.name().isEmpty()) {
            return watch.name();
        }
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        Bean beanAnnotation = AnnotationUtils.findAnnotation(method, Bean.class);
        if (beanAnnotation != null) {
            String[] names = beanAnnotation.name().length > 0 ? beanAnnotation.name() : beanAnnotation.value();
            if (names.length > 0 && names[0] != null && !names[0].isEmpty()) {
                return names[0];
            }
        }
        return method.getName();
    }

    private Object wrapCache(Object bean) {
        if (isGuavaCache(bean)) {
            return wrapGuavaCache(bean);
        }
        if (isCaffeineCache(bean)) {
            return wrapCaffeineCache(bean);
        }
        throw new IllegalStateException("unsupported cache type for @Watch, expected Caffeine or Guava cache but was "
                + bean.getClass().getName());
    }

    private boolean isCaffeineCache(Object bean) {
        try {
            Class<?> caffeineCacheClass = Class.forName("com.github.benmanes.caffeine.cache.Cache");
            return caffeineCacheClass.isInstance(bean);
        } catch (ClassNotFoundException e) {
            return false;
        }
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
        if (isGuava23()) {
            log.debug("detected Guava 23.x");
            return new Guava23CacheProxy((com.google.common.cache.Cache<?, ?>) bean);
        }
        try {
            Class.forName("com.google.common.cache.Cache");
            log.debug("detected Guava 21.x");
            return new Guava21CacheProxy((com.google.common.cache.Cache<?, ?>) bean);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Guava cache detected but no supported Guava version found", e);
        }
    }

    @SuppressWarnings("unchecked")
    private Object wrapCaffeineCache(Object bean) {
        if (isCaffeine3()) {
            log.debug("detected Caffeine 3.x");
            return new Caffeine3CacheProxy((com.github.benmanes.caffeine.cache.Cache<?, ?>) bean);
        }
        try {
            Class.forName("com.github.benmanes.caffeine.base.UnsafeAccess");
            log.debug("detected Caffeine 2.x");
            return new Caffeine2CacheProxy((com.github.benmanes.caffeine.cache.Cache<?, ?>) bean);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Caffeine cache detected but no supported Caffeine version found", e);
        }
    }

    private static boolean isCaffeine3() {
        Boolean present = caffeine3Present;
        if (present != null) {
            return present;
        }
        synchronized (WatchAspect.class) {
            if (caffeine3Present == null) {
                try {
                    Class.forName("com.github.benmanes.caffeine.cache.Policy$FixedRefresh");
                    caffeine3Present = Boolean.TRUE;
                } catch (ClassNotFoundException e) {
                    caffeine3Present = Boolean.FALSE;
                }
            }
            return caffeine3Present;
        }
    }

    private static boolean isGuava23() {
        Boolean present = guava23Present;
        if (present != null) {
            return present;
        }
        synchronized (WatchAspect.class) {
            if (guava23Present == null) {
                try {
                    Class.forName("com.google.common.util.concurrent.FluentFuture");
                    guava23Present = Boolean.TRUE;
                } catch (ClassNotFoundException e) {
                    guava23Present = Boolean.FALSE;
                }
            }
            return guava23Present;
        }
    }

}
