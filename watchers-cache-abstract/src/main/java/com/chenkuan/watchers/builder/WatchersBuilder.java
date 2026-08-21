package com.chenkuan.watchers.builder;


import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.watchers.Watchers;

/**
 * @author chenkuan
 */


public interface WatchersBuilder {

    Watchers buildWatchers(String beanName, Object cacheBean , CacheConfig cacheConfig);

}
