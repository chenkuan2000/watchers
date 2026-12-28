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
