package com.chenkuan.watchers;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 测试用最小内存缓存代理：验证 AbstractCacheProxy 的切换屏障 / 镜像 owner 语义。
 * 与具体缓存库无关，只实现屏障语义相关的原语。
 */
public class TestCacheProxies {

    private TestCacheProxies() {
    }

    /**
     * 内存代理：put / invalidate 走 runWrite + 镜像回调，供屏障与 owner 校验测试使用
     */
    public static class MemoryProxy extends AbstractCacheProxy {

        private volatile ConcurrentMap<Object, Object> store = new ConcurrentHashMap<>();

        @Override
        protected void swapInstance(Object newCache) {
            @SuppressWarnings("unchecked")
            ConcurrentMap<Object, Object> map = (ConcurrentMap<Object, Object>) newCache;
            this.store = map;
        }

        @Override
        public Object getExample() {
            return store;
        }

        @Override
        public Boolean isRecordingStats() {
            return Boolean.TRUE;
        }

        @Override
        public String cacheType() {
            return "memory";
        }

        @Override
        public int cacheVersion() {
            return 0;
        }

        @Override
        public void put(Object key, Object value) {
            runWrite(() -> {
                store.put(key, value);
                if (sync) {
                    mirrorPut(key, value);
                }
            });
        }

        @Override
        public void putAll(Map<?, ?> map) {
            runWrite(() -> {
                store.putAll(map);
                if (sync) {
                    mirrorPutAll(map);
                }
            });
        }

        @Override
        public void invalidate(Object key) {
            runWrite(() -> {
                store.remove(key);
                if (sync) {
                    mirrorInvalidate(key);
                }
            });
        }

        @Override
        public void invalidateAll(Iterable<?> keys) {
            runWrite(() -> {
                for (Object key : keys) {
                    store.remove(key);
                }
                if (sync) {
                    mirrorInvalidateAll(keys);
                }
            });
        }

        @Override
        public void invalidateAll() {
            runWrite(() -> {
                store.clear();
                if (sync) {
                    mirrorInvalidateAll();
                }
            });
        }

        @Override
        public void cleanUp() {
        }

        /**
         * 公开读锁入口，供测试断言「持读锁期间写锁被阻塞」
         */
        public void runWritePublic(Runnable action) {
            runWrite(action);
        }
    }
}
