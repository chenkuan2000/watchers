package com.chenkuan.watchers.cache.aspect;

import com.chenkuan.watchers.api.WatchersCacheClient;
import com.chenkuan.watchers.api.WatchersItselfClient;
import com.chenkuan.watchers.cache.watchers.WatchersContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;

/**
 * {@code WatchersDashboardClientEnable} 的分项开关切面：
 * 实现（继承）该标记接口的类，其方法受 {@link WatchersContext#isDashboardEnable()} 控制。
 *
 * @author chenkuan
 */
@Aspect
public class WatchersDashboardClientAspect extends AbstractWatchersClientAspect {

    private final WatchersContext context;

    public WatchersDashboardClientAspect(WatchersContext context) {
        this.context = context;
    }

    /**
     * 以 {@code target(WatchersDashboardClientEnable)} 为切点：只要目标对象实现了该标记接口
     * （含通过 {@code WatchersDashboardClient} / {@code WatchersClient} 间接实现），其公开方法都被拦截，
     * 由 {@link #isEnabled()} 决定放行或短路。
     */
    @Pointcut("target(com.chenkuan.watchers.api.WatchersDashboardClientEnable)")
    public void dashboardClientMethods() {
    }

    @Around("dashboardClientMethods()")
    public Object aroundDashboardClient(ProceedingJoinPoint joinPoint) throws Throwable {
        return around(joinPoint);
    }

    @Override
    protected boolean isDeclaredInOtherClient(MethodSignature signature) {
        return declaredIn(WatchersCacheClient.class, signature)
                || declaredIn(WatchersItselfClient.class, signature);
    }

    @Override
    protected boolean isEnabled() {
        return context.isDashboardEnable();
    }
}
