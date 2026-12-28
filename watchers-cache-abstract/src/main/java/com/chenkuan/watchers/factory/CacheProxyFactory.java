package com.chenkuan.watchers.factory;

import com.chenkuan.watchers.AbstractCacheProxy;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 缓存代理工厂注册表：按「缓存实例类型 + 运行时版本探测」把原始缓存包装成 watchers 代理。
 * <p>
 * 各版本模块注册自己的工厂项（声明能包装的缓存接口与版本特征类），
 * {@code WatchAspect} 只查表创建代理，不编译期依赖任何具体版本模块，
 * 也不再做跨版本反射嗅探——版本探测收敛在各版本工厂项自己的特征类判断里。
 * <p>
 * 同一缓存类型注册多个版本工厂时，先注册者优先；版本特征类不匹配则跳过，
 * 因此使用方类路径上只可能存在一个匹配的 Caffeine/Guava 版本。
 *
 * @author chenkuan
 */
public final class CacheProxyFactory {

    /**
     * 代理工厂项：声明支持的缓存类型、版本特征类与包装动作
     */
    public interface ProxyCreator {

        /**
         * 可包装的缓存实例类型（如 Caffeine / Guava 的 Cache 接口）
         */
        Class<?> cacheType();

        /**
         * 版本特征类名：运行时存在才认为本工厂项适用；{@code null} 表示不做版本区分
         */
        String versionMarkerClass();

        /**
         * 把原始缓存实例包装成 watchers 代理
         */
        AbstractCacheProxy create(Object cacheBean);
    }

    private static final List<ProxyCreator> CREATORS = new CopyOnWriteArrayList<>();

    private CacheProxyFactory() {
    }

    public static void register(ProxyCreator creator) {
        Objects.requireNonNull(creator, "creator must not be null");
        CREATORS.add(creator);
    }

    /**
     * 找到第一个「类型可赋值 + 版本特征类存在」的工厂项并创建代理
     *
     * @return 包装后的代理；没有任何工厂项匹配时返回 {@code null}，由调用方决定降级策略
     */
    public static AbstractCacheProxy create(Object cacheBean) {
        if (cacheBean == null) {
            return null;
        }
        for (ProxyCreator creator : CREATORS) {
            if (!creator.cacheType().isInstance(cacheBean)) {
                continue;
            }
            String marker = creator.versionMarkerClass();
            if (marker != null && !isPresent(marker)) {
                continue;
            }
            return creator.create(cacheBean);
        }
        return null;
    }

    private static boolean isPresent(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
