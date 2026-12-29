package com.chenkuan.watchers.cache.aspect;

import com.chenkuan.watchers.api.WatchersDashboardClient;
import com.chenkuan.watchers.api.WatchersItselfClient;
import com.chenkuan.watchers.cache.watchers.WatchersContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;

/**
 * {@code WatchersCacheClientEnable} 的分项开关切面：
 * 实现（继承）该标记接口的类，其方法受 {@link WatchersContext#isCacheEnable()} 控制。
 *
 * @author chenkuan
 */
@Aspect
public class WatchersCacheClientAspect extends AbstractWatchersClientAspect {

    private final WatchersContext context;

    public WatchersCacheClientAspect(WatchersContext context) {
        this.context = context;
    }

    /**
     * 以 {@code target(WatchersCacheClientEnable)} 为切点：只要目标对象实现了该标记接口
     * （含通过 {@code WatchersCacheClient} / {@code WatchersClient} 间接实现），其公开方法都被拦截，
     * 由 {@link #isEnabled()} 决定放行或短路。
     */
    @Pointcut("target(com.chenkuan.watchers.api.WatchersCacheClientEnable)")
    public void cacheClientMethods() {
    }

    @Around("cacheClientMethods()")
    public Object aroundCacheClient(ProceedingJoinPoint joinPoint) throws Throwable {
        return around(joinPoint);
    }

    @Override
    protected boolean isDeclaredInOtherClient(MethodSignature signature) {
        return declaredIn(WatchersDashboardClient.class, signature)
                || declaredIn(WatchersItselfClient.class, signature);
    }

    @Override
    protected boolean isEnabled() {
        return context.isCacheEnable();
    }
}
