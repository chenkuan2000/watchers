package com.chenkuan.watchers.factory;

import com.chenkuan.watchers.AbstractCacheProxy;
import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;
import com.chenkuan.watchers.copy.mirror.MirrorContext;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 镜像工厂注册表：按代理类型持有镜像创建器，与 {@link CacheExampleBuilderFactory} 同一套机制。
 * <p>
 * 各缓存版本模块在装配时注册自己的创建器（key 为版本代理类），
 * 编排层只按运行时代理类型查表创建镜像，不编译期依赖任何具体版本模块。
 * <p>
 * 生命周期：JVM 级静态状态；{@link #register(Class, MirrorCreator)} 按 key 幂等覆盖；
 * {@link #unregister(Class, MirrorCreator)} 带 owner 校验，只移除与入参同一实例的注册项，
 * 供容器关闭或测试清理使用。
 *
 * @author chenkuan
 */
public final class CacheMirrorFactory {

    /**
     * 镜像创建器：按上下文创建一个新镜像（每次同步任务一个，不复用实例）
     */
    @FunctionalInterface
    public interface MirrorCreator {
        AbstractCacheMirror create(MirrorContext context);
    }

    private static final Map<Class<?>, MirrorCreator> MIRROR_CREATOR_MAP = new ConcurrentHashMap<>();

    private CacheMirrorFactory() {
    }

    public static void register(Class<?> proxyType, MirrorCreator creator) {
        Objects.requireNonNull(proxyType, "proxyType must not be null");
        Objects.requireNonNull(creator, "creator must not be null");
        MIRROR_CREATOR_MAP.put(proxyType, creator);
    }

    /**
     * 注销镜像创建器（带 owner 校验）：仅当当前注册项与 {@code creator} 是同一实例时才移除
     */
    public static void unregister(Class<?> proxyType, MirrorCreator creator) {
        if (proxyType == null || creator == null) {
            return;
        }
        MIRROR_CREATOR_MAP.remove(proxyType, creator);
    }

    /**
     * 清空注册表（仅测试或容器完全关闭时使用）
     */
    public static void clear() {
        MIRROR_CREATOR_MAP.clear();
    }

    /**
     * 按代理类型创建镜像：优先精确匹配版本代理类，其次沿父类链找最近的可赋值注册项
     *
     * @throws IllegalStateException 没有任何已注册的创建器匹配该代理类型
     */
    public static AbstractCacheMirror create(AbstractCacheProxy proxy, MirrorContext context) {
        Objects.requireNonNull(proxy, "proxy must not be null");
        Objects.requireNonNull(context, "context must not be null");
        MirrorCreator creator = findCreator(proxy.getClass());
        if (creator == null) {
            throw new IllegalStateException("no cache mirror registered for proxy type: "
                    + proxy.getClass().getName());
        }
        return creator.create(context);
    }

    private static MirrorCreator findCreator(Class<?> proxyType) {
        //沿类层级自下而上：精确匹配优先，其次最近的父类注册项
        for (Class<?> c = proxyType; c != null && c != Object.class; c = c.getSuperclass()) {
            MirrorCreator creator = MIRROR_CREATOR_MAP.get(c);
            if (creator != null) {
                return creator;
            }
        }
        return null;
    }
}
