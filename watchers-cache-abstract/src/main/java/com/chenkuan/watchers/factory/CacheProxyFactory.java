package com.chenkuan.watchers.factory;

import com.chenkuan.watchers.AbstractCacheProxy;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 缓存代理工厂注册表：按「缓存实例类型 + 运行时版本探测」把原始缓存包装成 watchers 代理。
 * <p>
 * 各版本模块注册自己的工厂项（声明能包装的缓存接口、版本特征类与缺席特征类），
 * {@code WatchAspect} 只查表创建代理，不编译期依赖任何具体版本模块，
 * 也不再做跨版本反射嗅探——版本探测收敛在各版本工厂项自己的特征类判断里。
 * <p>
 * 匹配规则：类型可赋值 + 存在特征类存在（若有）+ 缺席特征类不存在（若有）。
 * <b>匹配不再依赖注册顺序</b>：版本判定由「存在类 / 缺席类」完整表达，
 * 注册顺序只影响同级候选中谁会先被尝试（同一缓存实现只会有一个版本匹配）。
 * <p>
 * 生命周期：注册表是 JVM 级静态状态。{@link #register(ProxyCreator)} 按创建器实现类幂等——
 * 重复注册替换原位项，不追加；{@link #unregister(ProxyCreator)} 供容器关闭（DisposableBean）
 * 或测试清理时注销自己的注册项，注销前校验是否本人（避免多 Context 误删他人注册）。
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
         * 版本特征类名：运行时存在才认为本工厂项适用；{@code null} 表示不做存在性判断
         */
        String versionMarkerClass();

        /**
         * 版本缺席特征类名：运行时必须不存在才认为本工厂项适用；{@code null} 表示不做缺席判断。
         * <p>
         * 用于「旧版本没有独有特征类」的情况（如 Guava 21）：声明新版本的特征类为缺席类，
         * 版本判定即自洽，不再依赖注册顺序兜底。
         */
        default String versionMarkerAbsentClass() {
            return null;
        }

        /**
         * 把原始缓存实例包装成 watchers 代理
         */
        AbstractCacheProxy create(Object cacheBean);
    }

    private static final List<ProxyCreator> CREATORS = new CopyOnWriteArrayList<>();

    private CacheProxyFactory() {
    }

    /**
     * 注册工厂项（幂等）：同一创建器实现类已注册时原位替换，不追加重复项
     */
    public static void register(ProxyCreator creator) {
        Objects.requireNonNull(creator, "creator must not be null");
        synchronized (CREATORS) {
            for (int i = 0; i < CREATORS.size(); i++) {
                if (CREATORS.get(i).getClass() == creator.getClass()) {
                    CREATORS.set(i, creator);
                    return;
                }
            }
            CREATORS.add(creator);
        }
    }

    /**
     * 注销工厂项（带 owner 校验）：只移除与入参同一实例的注册项，不影响后来者
     */
    public static void unregister(ProxyCreator creator) {
        if (creator == null) {
            return;
        }
        synchronized (CREATORS) {
            CREATORS.removeIf(existing -> existing == creator);
        }
    }

    /**
     * 清空注册表（仅测试或容器完全关闭时使用）
     */
    public static void clear() {
        CREATORS.clear();
    }

    /**
     * 找到第一个「类型可赋值 + 版本特征类存在 + 缺席特征类不存在」的工厂项并创建代理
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
            String absent = creator.versionMarkerAbsentClass();
            if (absent != null && isPresent(absent)) {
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
