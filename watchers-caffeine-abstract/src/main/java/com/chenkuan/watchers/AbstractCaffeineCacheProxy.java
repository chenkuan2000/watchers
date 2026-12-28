package com.chenkuan.watchers;


/**
 * @author chenkuan
 */


public abstract class AbstractCaffeineCacheProxy extends AbstractCacheProxy {

    @Override
    public String cacheType() {
        return "caffeine";
    }
}
