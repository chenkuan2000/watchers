package com.chenkuan.watchers.cache.aspect;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheEntrySnapshot;
import com.chenkuan.watchers.CacheSnapshot;
import com.chenkuan.watchers.CacheStatsSnapshot;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.SyncTaskInfo;
import com.chenkuan.watchers.api.WatchersClient;
import com.chenkuan.watchers.cache.watchers.WatchersConfig;
import com.chenkuan.watchers.cache.watchers.WatchersContext;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证三个分项切面各自拦截对应子接口、直接读取 {@link WatchersContext} 的短路行为，
 * 以及 {@link WatchersConfig} 对注解缺省值的覆盖。
 */
class WatchersClientAspectTest {

    @Test
    void allFeaturesDisabledReturnContractDefaultsWithoutInvokingTarget() {
        StubClient target = new StubClient();
        WatchersClient proxy = proxy(target, new WatchersContext(false, false, false));

        // Dashboard
        assertNull(proxy.getSnapshot("c"));
        assertTrue(proxy.listSnapshots().isEmpty());
        assertNull(proxy.getConfig("c"));
        assertTrue(proxy.listConfigs().isEmpty());
        assertNull(proxy.getSize("c"));
        assertTrue(proxy.getSizes().isEmpty());
        assertNull(proxy.getStats("c"));
        assertTrue(proxy.getStats().isEmpty());
        assertNull(proxy.getCacheKind("c"));
        assertTrue(proxy.listCacheNames().isEmpty());
        assertEquals(0, proxy.count());
        assertFalse(proxy.existsWatchers("c"));
        assertTrue(proxy.listEntries("c", 10).isEmpty());
        assertTrue(proxy.listEntries("c").isEmpty());

        // Cache
        proxy.add("c", "k", "v");
        proxy.addAll("c", Collections.emptyMap());
        assertTrue(proxy.listKeys("c").isEmpty());
        proxy.invalidate("c", "k");
        proxy.invalidateAll("c", Collections.singletonList("k"));
        proxy.clearCache("c");
        proxy.clearAll();
        proxy.cleanUp("c");
        proxy.cleanUpAll();

        // Itself
        assertNull(proxy.cacheReplace("c", new CacheConfig(), CacheSyncMode.NONE));
        assertNull(proxy.cacheReplace("c", new CacheConfig(), CacheSyncMode.NONE, Duration.ZERO));
        proxy.removeWatchers("c");
        proxy.removeAllWatchers();
        assertNull(proxy.getTask("t"));
        assertTrue(proxy.listTasks().isEmpty());

        assertTrue(target.calls.isEmpty(), "disabled client methods must not reach target: " + target.calls);
    }

    @Test
    void enabledFeatureProceedsAndOthersStayShortCircuited() {
        StubClient target = new StubClient();
        WatchersClient proxy = proxy(target, new WatchersContext(true, false, false));

        proxy.add("c", "k", "v");
        assertEquals(Arrays.asList("add"), target.calls);

        assertNull(proxy.getSnapshot("c"));
        assertNull(proxy.getTask("t"));
        assertEquals(Arrays.asList("add"), target.calls);
    }

    @Test
    void eachFeatureIsIndependent() {
        StubClient target = new StubClient();
        WatchersClient proxy = proxy(target, new WatchersContext(false, true, false));

        assertNotNull(proxy.getSnapshot("c"));
        assertEquals(Arrays.asList("getSnapshot"), target.calls);
        assertTrue(proxy.listKeys("c").isEmpty());
        assertNull(proxy.getTask("t"));
    }

    @Test
    void configBeanOverridesAnnotationDefaults() {
        // 注解缺省全开，用户 Bean 只关 dashboard：merge 后仅 dashboard 关闭
        WatchersContext context = WatchersContext.merge(true, true, true,
                new WatchersConfig(null, false, null));
        assertFalse(context.isDashboardEnable());
        assertTrue(context.isCacheEnable());
        assertTrue(context.isItselfEnable());

        // 未提供 Bean 时保持注解值
        WatchersContext noBean = WatchersContext.merge(false, true, false, null);
        assertFalse(noBean.isCacheEnable());
        assertTrue(noBean.isDashboardEnable());
        assertFalse(noBean.isItselfEnable());
    }

    private static WatchersClient proxy(StubClient target, WatchersContext context) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.setInterfaces(WatchersClient.class);
        factory.addAspect(new WatchersCacheClientAspect(context));
        factory.addAspect(new WatchersDashboardClientAspect(context));
        factory.addAspect(new WatchersItselfClientAspect(context));
        return factory.getProxy();
    }

    private static class StubClient implements WatchersClient {

        final List<String> calls = new ArrayList<>();

        @Override
        public CacheSnapshot getSnapshot(String cacheName) {
            calls.add("getSnapshot");
            return new CacheSnapshot(cacheName, "caffeine", 1L, null, null);
        }

        @Override
        public List<CacheSnapshot> listSnapshots() {
            calls.add("listSnapshots");
            return Collections.emptyList();
        }

        @Override
        public CacheConfig getConfig(String cacheName) {
            calls.add("getConfig");
            return new CacheConfig();
        }

        @Override
        public List<CacheConfig> listConfigs() {
            calls.add("listConfigs");
            return Collections.emptyList();
        }

        @Override
        public Long getSize(String cacheName) {
            calls.add("getSize");
            return 1L;
        }

        @Override
        public Map<String, Long> getSizes() {
            calls.add("getSizes");
            return Collections.emptyMap();
        }

        @Override
        public CacheStatsSnapshot getStats(String cacheName) {
            calls.add("getStats");
            return null;
        }

        @Override
        public Map<String, CacheStatsSnapshot> getStats() {
            calls.add("getStatsAll");
            return Collections.emptyMap();
        }

        @Override
        public String getCacheKind(String cacheName) {
            calls.add("getCacheKind");
            return "caffeine";
        }

        @Override
        public Set<String> listCacheNames() {
            calls.add("listCacheNames");
            return Collections.emptySet();
        }

        @Override
        public int count() {
            calls.add("count");
            return 1;
        }

        @Override
        public boolean existsWatchers(String cacheName) {
            calls.add("existsWatchers");
            return true;
        }

        @Override
        public List<CacheEntrySnapshot> listEntries(String cacheName, Integer limit) {
            calls.add("listEntries2");
            return Collections.emptyList();
        }

        @Override
        public List<CacheEntrySnapshot> listEntries(String cacheName) {
            calls.add("listEntries1");
            return Collections.emptyList();
        }

        @Override
        public void add(String cacheName, Object key, Object value) {
            calls.add("add");
        }

        @Override
        public void addAll(String cacheName, Map<?, ?> entries) {
            calls.add("addAll");
        }

        @Override
        public Set<Object> listKeys(String cacheName) {
            calls.add("listKeys");
            return Collections.emptySet();
        }

        @Override
        public void invalidate(String cacheName, Object key) {
            calls.add("invalidate");
        }

        @Override
        public void invalidateAll(String cacheName, Iterable<?> keys) {
            calls.add("invalidateAll");
        }

        @Override
        public void clearCache(String cacheName) {
            calls.add("clearCache");
        }

        @Override
        public void clearAll() {
            calls.add("clearAll");
        }

        @Override
        public void cleanUp(String cacheName) {
            calls.add("cleanUp");
        }

        @Override
        public void cleanUpAll() {
            calls.add("cleanUpAll");
        }

        @Override
        public SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig, CacheSyncMode mode) {
            calls.add("cacheReplace3");
            return null;
        }

        @Override
        public SyncTaskInfo cacheReplace(String cacheName, CacheConfig newCacheConfig,
                                         CacheSyncMode mode, Duration syncWindow) {
            calls.add("cacheReplace4");
            return null;
        }

        @Override
        public void removeWatchers(String cacheName) {
            calls.add("removeWatchers");
        }

        @Override
        public void removeAllWatchers() {
            calls.add("removeAllWatchers");
        }

        @Override
        public SyncTaskInfo getTask(String taskId) {
            calls.add("getTask");
            return null;
        }

        @Override
        public List<SyncTaskInfo> listTasks() {
            calls.add("listTasks");
            return Collections.emptyList();
        }
    }
}
