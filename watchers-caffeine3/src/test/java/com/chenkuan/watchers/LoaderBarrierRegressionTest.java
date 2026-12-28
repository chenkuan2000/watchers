package com.chenkuan.watchers;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P0-1 回归（Caffeine 3）：带 loader 的读取路径必须纳入切换屏障（runWrite 读锁）。
 */
class LoaderBarrierRegressionTest {

    @Test
    void caffeine3GetWithLoaderHoldsSwitchBarrier() throws Exception {
        Cache<Object, Object> raw = Caffeine.newBuilder().build();
        Caffeine3CacheProxy proxy = new Caffeine3CacheProxy(raw);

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

        CountDownLatch switchDone = new CountDownLatch(1);
        Cache<Object, Object> replacement = Caffeine.newBuilder().build();
        Thread switchThread = new Thread(() -> {
            proxy.switchAtomically(replacement, null);
            switchDone.countDown();
        }, "switch-t");
        switchThread.start();

        assertFalse(switchDone.await(200, TimeUnit.MILLISECONDS),
                "switch must wait for in-flight loader (barrier read lock)");

        releaseLoader.countDown();
        loaderThread.join(2000);
        switchThread.join(2000);

        assertTrue(switchDone.await(2, TimeUnit.SECONDS), "switch should complete after loader releases");
        assertEquals("v", loadedRef.get());
        assertEquals(replacement, proxy.getExample());
    }

    @Test
    void caffeine3GetAllWithLoaderHoldsSwitchBarrier() throws Exception {
        Cache<Object, Object> raw = Caffeine.newBuilder().build();
        Caffeine3CacheProxy proxy = new Caffeine3CacheProxy(raw);

        CountDownLatch loaderEntered = new CountDownLatch(1);
        CountDownLatch releaseLoader = new CountDownLatch(1);
        AtomicReference<Map<Object, Object>> loadedRef = new AtomicReference<>();

        Thread loaderThread = new Thread(() -> {
            loadedRef.set(proxy.getAll(Collections.singletonList("a"), keys -> {
                loaderEntered.countDown();
                awaitQuietly(releaseLoader);
                return Collections.singletonMap("a", "1");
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
}
