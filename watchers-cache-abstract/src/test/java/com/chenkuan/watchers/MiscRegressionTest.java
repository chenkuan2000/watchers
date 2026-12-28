package com.chenkuan.watchers;

import com.chenkuan.watchers.watchers.Watchers;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * watchers-cache-abstract 层回归测试：
 * <ul>
 *   <li>CacheConfig 防御拷贝（P1-5）</li>
 *   <li>AbstractCacheProxy 镜像 owner 校验（P0-2 加固）</li>
 *   <li>AbstractCacheMirror.enableTripleWrite 不再额外回放（P1-3）</li>
 *   <li>Watchers.normalizeLimit 条目硬上限（P2-8a）</li>
 * </ul>
 */
class MiscRegressionTest {

    @Test
    void cacheConfigCopyIsIndependent() {
        CacheConfig original = CacheConfig.builder()
                .cacheName("c")
                .maxSize(100L)
                .expireAfterWrite(Duration.ofSeconds(30))
                .build();
        CacheConfig copy = original.copy();
        copy.setCacheName("other");
        copy.setMaxSize(200L);

        assertEquals("c", original.getCacheName());
        assertEquals(100L, original.getMaxSize());
        assertEquals("other", copy.getCacheName());
        assertEquals(200L, copy.getMaxSize());
    }

    @Test
    void stopSyncWithOwnerOnlyRemovesOwnMirror() {
        TestCacheProxies.MemoryProxy proxy = new TestCacheProxies.MemoryProxy();
        CacheMirror<Object, Object> first = new NoopMirror();
        CacheMirror<Object, Object> second = new NoopMirror();

        proxy.startSync(first);
        assertSame(first, proxy.getMirror());

        // 别的 owner 来摘：无效
        proxy.stopSync(second);
        assertTrue(proxy.isSync());
        assertSame(first, proxy.getMirror());

        // 本人来摘：生效
        proxy.stopSync(first);
        assertTrue(!proxy.isSync());
        assertNull(proxy.getMirror());

        // second 挂上后，first 再摘不能误伤
        proxy.startSync(second);
        proxy.stopSync(first);
        assertTrue(proxy.isSync());
        assertSame(second, proxy.getMirror());
    }

    @Test
    void enableTripleWriteDoesNotFlushBuffer() {
        RecordingMirror mirror = new RecordingMirror();
        mirror.afterPut("k", "v");
        mirror.flushBuffer();
        mirror.enableTripleWrite();

        // enableTripleWrite 不应触发额外回放：仅显式首刷 1 次
        assertEquals(1, mirror.flushCalls.get());
    }

    @Test
    void normalizeLimitCapsEntries() {
        assertEquals(Watchers.MAX_ENTRIES_SIZE, Watchers.normalizeLimit(null));
        assertEquals(Watchers.MAX_ENTRIES_SIZE, Watchers.normalizeLimit(0));
        assertEquals(Watchers.MAX_ENTRIES_SIZE, Watchers.normalizeLimit(-5));
        assertEquals(Watchers.MAX_ENTRIES_SIZE, Watchers.normalizeLimit(Watchers.MAX_ENTRIES_SIZE + 1));
        assertEquals(10, Watchers.normalizeLimit(10));
        assertNotNull(Watchers.normalizeLimit(1));
    }

    /**
     * 无操作镜像
     */
    private static final class NoopMirror implements CacheMirror<Object, Object> {
        @Override
        public void afterPut(Object key, Object value) {
        }

        @Override
        public void afterPutAll(Map<? extends Object, ? extends Object> map) {
        }

        @Override
        public void afterInvalidate(Object key) {
        }

        @Override
        public void afterInvalidateAll(Iterable<? extends Object> keys) {
        }

        @Override
        public void afterInvalidateAll() {
        }
    }

    /**
     * 可统计回放次数的镜像
     */
    private static final class RecordingMirror
            extends com.chenkuan.watchers.copy.mirror.AbstractCacheMirror {

        final AtomicInteger flushCalls = new AtomicInteger();
        static final Map<Object, Object> TARGET = new ConcurrentHashMap<>();

        RecordingMirror() {
            super(new com.chenkuan.watchers.copy.mirror.MirrorContext() {
                @Override
                public String getCacheName() {
                    return "rec";
                }

                @Override
                public CacheConfig getNewConfig() {
                    return new CacheConfig();
                }

                @Override
                public CacheSyncMode getMode() {
                    return CacheSyncMode.REALTIME;
                }

                @Override
                public Duration getSyncWindow() {
                    return Duration.ZERO;
                }

                @Override
                public AbstractCacheProxy getOldProxy() {
                    return null;
                }

                @Override
                public Object getOldCache() {
                    return null;
                }

                @Override
                public Object getNewCache() {
                    return TARGET;
                }

                @Override
                public void replaceCache() {
                }
            });
        }

        @Override
        public void flushBuffer() {
            flushCalls.incrementAndGet();
            // 调用父类真实实现，验证 enableTripleWrite 不隐含回放
            super.flushBuffer();
        }

        @Override
        public void copyEntries() {
        }

        @Override
        protected void putToNewWithTtl(Object key, Object value, long remainingMillis) {
            TARGET.put(key, value);
        }

        @Override
        protected long bufferTtlBaselineMillis() {
            return -1L;
        }

        @Override
        protected void putToNew(Object key, Object value) {
            TARGET.put(key, value);
        }

        @Override
        protected void putAllToNew(Map<? extends Object, ? extends Object> map) {
            TARGET.putAll(map);
        }

        @Override
        protected void invalidateNew(Object key) {
            TARGET.remove(key);
        }

        @Override
        protected void invalidateAllNew(Iterable<?> keys) {
            for (Object key : keys) {
                TARGET.remove(key);
            }
        }

        @Override
        protected void invalidateAllNew() {
            TARGET.clear();
        }
    }
}
