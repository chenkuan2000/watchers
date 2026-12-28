package com.chenkuan.watchers.copy;

import com.chenkuan.watchers.CacheConfig;
import com.chenkuan.watchers.CacheSyncMode;
import com.chenkuan.watchers.cache.watchers.WatchersRegistrar;
import com.chenkuan.watchers.copy.mirror.AbstractCacheMirror;
import com.chenkuan.watchers.copy.mirror.MirrorContext;
import com.chenkuan.watchers.copy.task.CacheCamp;
import com.chenkuan.watchers.copy.task.SyncTask;
import com.chenkuan.watchers.copy.task.SyncTaskStatus;
import com.chenkuan.watchers.copy.task.TaskManager;
import com.chenkuan.watchers.copy.template.RealtimeConsistentSyncTemplate;
import com.chenkuan.watchers.copy.template.RealtimeSyncTemplate;
import com.chenkuan.watchers.copy.template.SyncTemplateFactory;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * watchers-core 回归测试：
 * <ul>
 *   <li>P0-2：所有替换任务统一入池串行；提交顺序 = 执行顺序；长任务执行期间后续任务不插队</li>
 *   <li>P1-3：真实镜像回放次数 = 2，与探针校验口径一致</li>
 *   <li>P1-5：CacheSyncService 入口不修改调用方传入的 CacheConfig</li>
 * </ul>
 */
class TemplateAndTaskRegressionTest {

    @Test
    void allTasksArePooledAndExecuteInSubmitOrder() throws Exception {
        TaskManager manager = new TaskManager();
        try {
            List<String> order = new ArrayList<>();
            CountDownLatch firstStarted = new CountDownLatch(1);
            CountDownLatch releaseFirst = new CountDownLatch(1);
            AtomicInteger executed = new AtomicInteger();

            OrderTask first = new OrderTask(order, "task-1", executed, () -> {
                firstStarted.countDown();
                awaitQuietly(releaseFirst);
            });
            OrderTask second = new OrderTask(order, "task-2", executed, null);
            OrderTask third = new OrderTask(order, "task-3", executed, null);

            manager.submit(first);
            assertTrue(firstStarted.await(2, TimeUnit.SECONDS), "long task should start");

            // 长任务在途时提交两个轻量任务：统一入池，不得在调用线程插队执行
            manager.submit(second);
            manager.submit(third);

            Thread.sleep(150);
            assertEquals(1, executed.get(), "second/third must wait for the in-flight long task");
            assertEquals(0, second.executions.get(), "second must not run before first finishes");

            releaseFirst.countDown();
            awaitExecuted(third, 1);

            assertEquals(Arrays.asList("task-1", "task-2", "task-3"), order,
                    "execution order must equal submit order");
            assertEquals(1, second.executions.get());
            assertEquals(1, third.executions.get());
        } finally {
            manager.destroy();
        }
    }

    @Test
    void realMirrorFlushesExactlyTwiceForRealtimeTemplates() {
        CountingMirror mirror = new CountingMirror(CacheSyncMode.REALTIME);
        new RealtimeSyncTemplate().execute(mirror);
        assertEquals(2, mirror.flushCalls.get(), "REALTIME must replay exactly twice");

        CountingMirror consistent = new CountingMirror(CacheSyncMode.REALTIME_CONSISTENT);
        new RealtimeConsistentSyncTemplate().execute(consistent);
        assertEquals(2, consistent.flushCalls.get(), "REALTIME_CONSISTENT must replay exactly twice");
    }

    @Test
    void syncTemplateFactoryResolvesRealtimeTemplates() {
        // 模板工厂静态初始化会跑探针一致性校验（失败会抛 IllegalStateException）
        assertNotSame(SyncTemplateFactory.get(CacheSyncMode.REALTIME),
                SyncTemplateFactory.get(CacheSyncMode.REALTIME_CONSISTENT));
        assertTrue(SyncTemplateFactory.get(CacheSyncMode.REALTIME) instanceof RealtimeSyncTemplate);
        assertTrue(SyncTemplateFactory.get(CacheSyncMode.REALTIME_CONSISTENT)
                instanceof RealtimeConsistentSyncTemplate);
    }

    @Test
    void syncReplaceDoesNotMutateCallerConfig() {
        WatchersRegistrar registrar = new WatchersRegistrar();
        TaskManager manager = new TaskManager();
        try {
            CacheSyncService service = new CacheSyncService(registrar, manager);
            CacheConfig callerConfig = new CacheConfig();
            callerConfig.setMaxSize(10L);

            // 缓存 bean 不存在：任务会 FAILED，但入口拷贝不应回写调用方对象
            try {
                service.syncReplace("demoCache", callerConfig, CacheSyncMode.NONE, Duration.ZERO);
            } catch (RuntimeException ignored) {
                // 预期：任务可能同步返回或异步失败
            }

            assertNull(callerConfig.getCacheName(), "caller config cacheName must not be mutated");
            assertNull(callerConfig.getCacheType(), "caller config cacheType must not be mutated");
            assertNull(callerConfig.getCacheVersion(), "caller config cacheVersion must not be mutated");
            assertEquals(10L, callerConfig.getMaxSize());
        } finally {
            manager.destroy();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void awaitExecuted(OrderTask task, int expected) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            if (task.executions.get() >= expected) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("task did not execute in time: " + task.tag);
    }

    /**
     * 记录执行顺序的测试任务：覆写 execute 记录序号并执行 body，保留父类状态语义
     */
    private static final class OrderTask extends SyncTask {

        final AtomicInteger executions = new AtomicInteger();
        private final List<String> order;
        private final String tag;
        private final AtomicInteger executed;
        private final Runnable body;

        OrderTask(List<String> order, String tag, AtomicInteger executed, Runnable body) {
            super(new CacheCamp("test", new CacheConfig(), CacheSyncMode.NONE,
                    Duration.ZERO, new WatchersRegistrar()));
            this.order = order;
            this.tag = tag;
            this.executed = executed;
            this.body = body;
        }

        @Override
        public void execute() {
            executions.incrementAndGet();
            executed.incrementAndGet();
            synchronized (order) {
                order.add(tag);
            }
            if (body != null) {
                body.run();
            }
        }
    }

    /**
     * 统计真实 flushBuffer 调用次数的镜像：只覆写被观测方法，其余沿用抽象层默认行为
     */
    private static final class CountingMirror extends AbstractCacheMirror {

        final AtomicInteger flushCalls = new AtomicInteger();

        CountingMirror(CacheSyncMode mode) {
            super(new MirrorContext() {
                @Override
                public String getCacheName() {
                    return "counting";
                }

                @Override
                public CacheConfig getNewConfig() {
                    return new CacheConfig();
                }

                @Override
                public CacheSyncMode getMode() {
                    return mode;
                }

                @Override
                public Duration getSyncWindow() {
                    return Duration.ZERO;
                }

                @Override
                public com.chenkuan.watchers.AbstractCacheProxy getOldProxy() {
                    return null;
                }

                @Override
                public Object getOldCache() {
                    return null;
                }

                @Override
                public Object getNewCache() {
                    return new Object();
                }

                @Override
                public void replaceCache() {
                }
            });
        }

        @Override
        public void flushBuffer() {
            flushCalls.incrementAndGet();
        }

        @Override
        public void copyEntries() {
        }

        // 无真实代理：捕获 / 排他拷贝直接执行，只观测模板编排本身
        @Override
        public void startCapture() {
        }

        @Override
        public void runExclusiveCopy(Runnable action) {
            action.run();
        }

        @Override
        protected void putToNewWithTtl(Object key, Object value, long remainingMillis) {
        }

        @Override
        protected long bufferTtlBaselineMillis() {
            return -1L;
        }

        @Override
        protected void putToNew(Object key, Object value) {
        }

        @Override
        protected void putAllToNew(Map<? extends Object, ? extends Object> map) {
        }

        @Override
        protected void invalidateNew(Object key) {
        }

        @Override
        protected void invalidateAllNew(Iterable<?> keys) {
        }

        @Override
        protected void invalidateAllNew() {
        }
    }
}
