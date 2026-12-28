package com.chenkuan.watchers.builder;


import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.watchers.Watchers;

/**
 * @author chenkuan
 */


public interface WatchersBuilder {

    Watchers buildWatchers(String beanName, Object cacheBean , CacheConfig cacheConfig);

    /**
     * 从 {@code WatchersBuilderFactory} 注销本构建器（带 owner 校验，只移除自己）。
     * 容器关闭（DisposableBean#destroy）或测试清理时调用
     */
    default void unregister() {
    }

}
