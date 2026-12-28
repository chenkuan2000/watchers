package com.chenkuan.watchers;

import com.chenkuan.watchers.copy.mirror.Caffeine3CacheMirror;
import com.chenkuan.watchers.factory.CacheMirrorFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

/**
 * Caffeine 3.x 镜像注册器：把 {@link Caffeine3CacheMirror} 的创建器注册到镜像工厂。
 * <p>
 * 镜像实例与同步任务一一对应（持有新旧实例与缓冲），不能作为单例 Bean 复用，
 * 因此注册动作由本无状态 Bean 承担，Spring 装配时回调 {@link #afterPropertiesSet()}。
 *
 * @author chenkuan
 */
public class Caffeine3CacheMirrorRegistrar implements InitializingBean, DisposableBean {

    private final CacheMirrorFactory.MirrorCreator creator = Caffeine3CacheMirror::new;

    @Override
    public void destroy() {
        CacheMirrorFactory.unregister(Caffeine3CacheProxy.class, creator);
    }

    @Override
    public void afterPropertiesSet() {
        register();
    }

    /**
     * 注册镜像创建器。非 Spring 场景（如测试）可直接调用
     */
    public void register() {
        CacheMirrorFactory.register(Caffeine3CacheProxy.class, creator);
    }
}
