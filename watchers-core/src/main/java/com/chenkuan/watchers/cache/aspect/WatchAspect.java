package com.chenkuan.watchers.cache.aspect;

import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.factory.CacheProxyFactory;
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

    /**
     * 本切面所属容器的注册器（实例级，避免多 Context 共享静态状态）
     */
    private final WatchersRegistrar watchersRegistrar;

    public WatchAspect(WatchersRegistrar watchersRegistrar) {
        this.watchersRegistrar = watchersRegistrar;
    }

    @Pointcut("@annotation(com.chenkuan.watchers.cache.aspect.Watch)")
    public void pointCut() {
    }

    @Around("@annotation(watch)")
    public Object aroundWatchAnnotation(ProceedingJoinPoint joinPoint, Watch watch) throws Throwable {
        // 业务 @Bean 方法本身的异常必须原样抛出，不做任何兜底
        Object bean = joinPoint.proceed();
        if (bean == null) {
            return null;
        }

        String beanName;
        Object proxy;
        try {
            beanName = resolveBeanName(joinPoint, watch);
            proxy = wrapCache(bean);
            if (!(proxy instanceof AbstractCacheProxy)) {
                throw new IllegalStateException("unable to wrap cache bean as watchers proxy, beanName=" + beanName
                        + ", type=" + bean.getClass().getName());
            }
        } catch (Throwable t) {
            log.warn("watchers failed to wrap cache bean, fallback to the original unproxied cache (fail-open)", t);
            return bean;
        }

        try {
            // 注册代理实例，保证监控/热替换与 Spring 容器中的 bean 是同一引用
            watchersRegistrar.createWatchers(beanName, proxy, bean.getClass());
        } catch (Throwable t) {
            log.warn("watchers failed to register cache [{}], fallback to the original unproxied cache (fail-open)",
                    beanName, t);
            return bean;
        }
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

    /**
     * 按代理工厂注册表包装缓存：各版本模块注册自己的工厂项（含版本特征类判断），
     * 本切面不编译期依赖任何版本模块，也不做跨版本反射嗅探
     */
    private Object wrapCache(Object bean) {
        AbstractCacheProxy proxy = CacheProxyFactory.create(bean);
        if (proxy == null) {
            throw new IllegalStateException("unsupported cache type for @Watch, expected Caffeine or Guava cache but was "
                    + bean.getClass().getName());
        }
        return proxy;
    }

}
