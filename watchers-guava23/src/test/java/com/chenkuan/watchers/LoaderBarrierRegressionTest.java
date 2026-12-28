package com.chenkuan.watchers;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P0-1 回归（Guava 23）：get(key, Callable) 必须纳入切换屏障（runWriteChecked 读锁），
 * 且受检异常 ExecutionException 原样透传。
 */
class LoaderBarrierRegressionTest {

    @Test
    void guava23GetWithLoaderHoldsSwitchBarrier() throws Exception {
        Cache<Object, Object> raw = CacheBuilder.newBuilder().build();
        Guava23CacheProxy proxy = new Guava23CacheProxy(raw);

        CountDownLatch loaderEntered = new CountDownLatch(1);
        CountDownLatch releaseLoader = new CountDownLatch(1);
        AtomicReference<Object> loadedRef = new AtomicReference<>();

        Thread loaderThread = new Thread(() -> {
            try {
                loadedRef.set(proxy.get("k", () -> {
                    loaderEntered.countDown();
                    awaitQuietly(releaseLoader);
                    return "v";
                }));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "loader-t");

        loaderThread.start();
        assertTrue(loaderEntered.await(2, TimeUnit.SECONDS), "loader should start");

        CountDownLatch switchDone = new CountDownLatch(1);
        Cache<Object, Object> replacement = CacheBuilder.newBuilder().build();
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
    void guava23LoaderExecutionExceptionPassesThrough() {
        Cache<Object, Object> raw = CacheBuilder.newBuilder().build();
        Guava23CacheProxy proxy = new Guava23CacheProxy(raw);

        boolean threw = false;
        try {
            proxy.get("k", () -> {
                throw new java.util.concurrent.ExecutionException(new IllegalStateException("boom"));
            });
        } catch (java.util.concurrent.ExecutionException e) {
            threw = true;
            assertTrue(hasCauseMessage(e, "boom"), "cause chain should preserve loader exception");
        }
        assertTrue(threw, "ExecutionException must pass through unwrapped");
    }

    private static boolean hasCauseMessage(Throwable t, String expected) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (expected.equals(c.getMessage())) {
                return true;
            }
        }
        return false;
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
