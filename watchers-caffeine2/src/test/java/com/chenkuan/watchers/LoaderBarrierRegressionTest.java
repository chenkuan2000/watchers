package com.chenkuan.watchers;

import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.CacheSyncService;
import com.chenkuan.watchers.copy.task.TaskManager;
import com.chenkuan.watchers.factory.CacheExampleBuilderFactory;
import com.chenkuan.watchers.factory.CacheMirrorFactory;
import com.chenkuan.watchers.factory.WatchersBuilderFactory;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P0-1 回归：带 loader 的读取路径必须纳入切换屏障（runWrite 读锁），
 * 不允许与 switchAtomically（写锁）并发交错，防止旧 loader 在切换后回填镜像。
 */
class LoaderBarrierRegressionTest {

    @AfterEach
    void cleanFixtures() {
        CacheMirrorFactory.clear();
        WatchersBuilderFactory.clear();
    }

    @Test
    void caffeine2GetWithLoaderHoldsSwitchBarrier() throws Exception {
        Cache<Object, Object> raw = Caffeine.newBuilder().build();
        Caffeine2CacheProxy proxy = new Caffeine2CacheProxy(raw);

        CountDownLatch loaderEntered = new CountDownLatch(1);
        CountDownLatch releaseLoader = new CountDownLatch(1);
        AtomicReference<Object> loadedRef = new AtomicReference<>();

        Thread loaderThread = new Thread(() -> {
            loadedRef.set(proxy.get("k", k -> {
                loaderEntered.countDown();
                awaitQuietly(releaseLoader);
                return "v";
            }));
        }, "loader-t");

        loaderThread.start();
        assertTrue(loaderEntered.await(2, TimeUnit.SECONDS), "loader should start");

        // loader 持读锁期间，切换（写锁）必须被阻塞
        CountDownLatch switchDone = new CountDownLatch(1);
        Cache<Object, Object> replacement = Caffeine.newBuilder().build();
        Thread switchThread = new Thread(() -> {
            proxy.switchAtomically(replacement, null);
            switchDone.countDown();
        }, "switch-t");
        switchThread.start();

        assertFalse(switchDone.await(200, TimeUnit.MILLISECONDS),
                "switch must wait for in-flight loader (barrier read lock)");
        assertEquals(1, switchDone.getCount());

        releaseLoader.countDown();
        loaderThread.join(2000);
        switchThread.join(2000);

        assertTrue(switchDone.await(2, TimeUnit.SECONDS), "switch should complete after loader releases");
        assertEquals("v", loadedRef.get());
        assertEquals(replacement, proxy.getExample());
    }

    @Test
    void caffeine2GetAllWithLoaderHoldsSwitchBarrier() throws Exception {
        Cache<Object, Object> raw = Caffeine.newBuilder().build();
        Caffeine2CacheProxy proxy = new Caffeine2CacheProxy(raw);

        CountDownLatch loaderEntered = new CountDownLatch(1);
        CountDownLatch releaseLoader = new CountDownLatch(1);
        AtomicReference<Map<Object, Object>> loadedRef = new AtomicReference<>();

        Thread loaderThread = new Thread(() -> {
            loadedRef.set(proxy.getAll(java.util.Collections.singletonList("a"), keys -> {
                loaderEntered.countDown();
                awaitQuietly(releaseLoader);
                return java.util.Collections.singletonMap("a", "1");
            }));
        }, "loader-all-t");

        loaderThread.start();
        assertTrue(loaderEntered.await(2, TimeUnit.SECONDS), "getAll loader should start");

        CountDownLatch switchDone = new CountDownLatch(1);
        Cache<Object, Object> replacement = Caffeine.newBuilder().build();
        Thread switchThread = new Thread(() -> {
            proxy.switchAtomically(replacement, null);
            switchDone.countDown();
        }, "switch-all-t");
        switchThread.start();

        assertFalse(switchDone.await(200, TimeUnit.MILLISECONDS),
                "switch must wait for in-flight getAll loader");

        releaseLoader.countDown();
        loaderThread.join(2000);
        switchThread.join(2000);

        assertTrue(switchDone.await(2, TimeUnit.SECONDS));
        assertNotNull(loadedRef.get());
        assertEquals("1", loadedRef.get().get("a"));
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 端到端冒烟：REALTIME 替换 + 并发 loader 读取，任务成功、新实例拿到数据
     */
    @Test
    void realtimeReplaceWithConcurrentLoaderCompletes() throws Exception {
        Cache<Object, Object> raw = Caffeine.newBuilder().build();
        raw.put("seed", "seedValue");
        Caffeine2CacheProxy proxy = new Caffeine2CacheProxy(raw);

        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
        try {
            ctx.registerBean("registrar", WatchersRegistrar.class);
            ctx.registerBean("taskManager", TaskManager.class);
            ctx.registerBean("cacheSyncService", CacheSyncService.class);
            ctx.registerBean("testCache", Caffeine2CacheProxy.class, () -> proxy);
            ctx.refresh();

            WatchersRegistrar registrar = ctx.getBean(WatchersRegistrar.class);
            CacheSyncService syncService = ctx.getBean(CacheSyncService.class);
            WatchersBuilderFactory.register(Cache.class, new Caffeine2WatchersBuilder());
            new Caffeine2CacheBuilder().register();
            new Caffeine2CacheMirrorRegistrar().register();
            registrar.createWatchers("testCache", proxy, Caffeine2CacheProxy.class);

            // 并发 loader 读取
            Thread loader = new Thread(() -> {
                for (int i = 0; i < 200; i++) {
                    proxy.get("k" + i, k -> "v" + k);
                }
            }, "concurrent-loader");
            loader.start();

            com.chenkuan.watchers.SyncTaskInfo info = syncService.syncReplace(
                    "testCache",
                    CacheConfig.builder().maxSize(1000L).build(),
                    com.chenkuan.watchers.CacheSyncMode.REALTIME,
                    java.time.Duration.ofMillis(20));
            long deadline = System.currentTimeMillis() + 5000;
            while (System.currentTimeMillis() < deadline && !info.isFinished()) {
                Thread.sleep(10);
            }
            assertTrue(info.isFinished(), "replace task should finish");
            assertTrue(info.isSuccess(), "replace task should succeed: " + info.getFailureMessage());
            loader.join(3000);
            assertFalse(loader.isAlive(), "loader must not be blocked forever by switch");
            assertNotNull(proxy.getIfPresent("seed"));
            // 清理全局注册项，避免影响同 JVM 后续测试类
            CacheMirrorFactory.clear();
            CacheExampleBuilderFactory.clear();
            WatchersBuilderFactory.clear();
        } finally {
            CacheMirrorFactory.clear();
            CacheExampleBuilderFactory.clear();
            WatchersBuilderFactory.clear();
            ctx.close();
        }
    }
}
