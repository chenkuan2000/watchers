package com.chenkuan.watchers.cache.aspect;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;

import java.lang.reflect.Method;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 三个客户端分项切面的公共骨架：开关打开则放行，关闭则按接口契约返回空值 / 空操作。
 * 各分项切面只负责两件事——声明自己的切点、回答自己的开关是否打开。
 *
 * @author chenkuan
 */
abstract class AbstractWatchersClientAspect {

    /**
     * 本切面对应的分项开关是否打开。
     */
    protected abstract boolean isEnabled();

    /**
     * 当前被拦截方法是否声明在其它两个客户端能力接口中。
     * <p>
     * 聚合接口 {@code WatchersClient} 同时继承了三个 {@code *ClientEnable}，若仅按
     * {@code target(*ClientEnable)} 或 {@code execution(*ClientEnable+.*(..))} 匹配，
     * 三个切面会命中同一份代理上的全部方法并互相短路。因此切点以 Enable 接口表达契约，
     * 通知内再按方法声明所在的客户端接口做归属隔离。
     */
    protected abstract boolean isDeclaredInOtherClient(MethodSignature signature);

    /**
     * 各分项切面的 @Around 统一走这里。
     */
    protected Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        if (isDeclaredInOtherClient(signature)) {
            return joinPoint.proceed();
        }
        if (isEnabled()) {
            return joinPoint.proceed();
        }
        return defaultValue(signature.getReturnType());
    }

    /**
     * 判断方法是否在指定客户端接口上声明（按方法名 + 参数类型精确匹配）。
     */
    protected static boolean declaredIn(Class<?> clientInterface, MethodSignature signature) {
        try {
            Method method = clientInterface.getMethod(signature.getName(), signature.getParameterTypes());
            return method != null;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /**
     * 按接口契约生成开关关闭时的返回值：原始类型零值、集合/Map 空容器、其余引用类型 null。
     */
    private static Object defaultValue(Class<?> returnType) {
        if (returnType == void.class || returnType == Void.class) {
            return null;
        }
        if (returnType == boolean.class) {
            return Boolean.FALSE;
        }
        if (returnType == byte.class) {
            return (byte) 0;
        }
        if (returnType == short.class) {
            return (short) 0;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == float.class) {
            return 0F;
        }
        if (returnType == double.class) {
            return 0D;
        }
        if (returnType == char.class) {
            return '\u0000';
        }
        if (Set.class.isAssignableFrom(returnType)) {
            return Collections.emptySet();
        }
        if (List.class.isAssignableFrom(returnType)) {
            return Collections.emptyList();
        }
        if (Map.class.isAssignableFrom(returnType)) {
            return Collections.emptyMap();
        }
        if (Collection.class.isAssignableFrom(returnType)) {
            return Collections.emptyList();
        }
        return null;
    }
}
