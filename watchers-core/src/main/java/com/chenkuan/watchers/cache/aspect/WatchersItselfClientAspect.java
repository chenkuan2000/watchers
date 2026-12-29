package com.chenkuan.watchers.cache.aspect;

import com.chenkuan.watchers.api.WatchersCacheClient;
import com.chenkuan.watchers.api.WatchersDashboardClient;
import com.chenkuan.watchers.cache.watchers.WatchersContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;

/**
 * {@code WatchersItselfClientEnable} 的分项开关切面：
 * 实现（继承）该标记接口的类，其方法受 {@link WatchersContext#isItselfEnable()} 控制。
 *
 * @author chenkuan
 */
@Aspect
public class WatchersItselfClientAspect extends AbstractWatchersClientAspect {

    private final WatchersContext context;

    public WatchersItselfClientAspect(WatchersContext context) {
        this.context = context;
    }

    /**
     * 以 {@code target(WatchersItselfClientEnable)} 为切点：只要目标对象实现了该标记接口
     * （含通过 {@code WatchersItselfClient} / {@code WatchersClient} 间接实现），其公开方法都被拦截，
     * 由 {@link #isEnabled()} 决定放行或短路。
     */
    @Pointcut("target(com.chenkuan.watchers.api.WatchersItselfClientEnable)")
    public void itselfClientMethods() {
    }

    @Around("itselfClientMethods()")
    public Object aroundItselfClient(ProceedingJoinPoint joinPoint) throws Throwable {
        return around(joinPoint);
    }

    @Override
    protected boolean isDeclaredInOtherClient(MethodSignature signature) {
        return declaredIn(WatchersCacheClient.class, signature)
                || declaredIn(WatchersDashboardClient.class, signature);
    }

    @Override
    protected boolean isEnabled() {
        return context.isItselfEnable();
    }
}
