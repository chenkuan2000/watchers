package com.chenkuan.watchers.watchers;


import com.chenkuan.watchers.CacheConfig;

/**
 * @author chenkuan
 */


public abstract class Watchers {

    public abstract String getName();

    public abstract Long getSize();

    public abstract CacheConfig getConfig();
}
