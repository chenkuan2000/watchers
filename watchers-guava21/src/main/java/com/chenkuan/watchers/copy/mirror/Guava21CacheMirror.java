package com.chenkuan.watchers.copy.mirror;

/**
 * Guava 21.x 缓存同步镜像。
 * <p>
 * 拷贝与写原语、TTL 边界（不迁移 TTL，按新实例完整 TTL 计时）都在
 * {@link AbstractGuavaCacheMirror} 实现；工厂注册由
 * {@code Guava21CacheMirrorRegistrar} 承担（镜像与任务一一对应，不做单例 Bean）。
 *
 * @author chenkuan
 */
public class Guava21CacheMirror extends AbstractGuavaCacheMirror {

    public Guava21CacheMirror(MirrorContext cacheCamp) {
        super(cacheCamp);
    }
}
