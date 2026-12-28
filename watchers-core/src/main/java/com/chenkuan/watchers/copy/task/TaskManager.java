package com.chenkuan.watchers.copy.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.chenkuan.watchers.SyncTaskInfo;
import org.springframework.beans.factory.DisposableBean;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 任务管理中心。
 * <p>
 * 执行模型分两条路：
 * <ul>
 *   <li><b>直接执行</b>：无需拷贝存量、也无需等待预热窗口的任务（如 NONE、零窗口退化后的纯切换），
 *       操作本身很轻，直接在调用线程完成，提交即终态；</li>
 *   <li><b>入池执行</b>：需要拷贝存量或等待窗口的任务（可能有耗时拷贝与窗口 sleep），
 *       放入单线程池串行执行，避免多个热替换并发执行互相干扰。</li>
 * </ul>
 * 线程池固定 1 个线程、队列容量 {@value #QUEUE_CAPACITY}，在途（执行中 + 排队中）总数上限
 * {@value #MAX_IN_FLIGHT}，超出时直接抛 {@link RejectedExecutionException} 拒绝，
 * 不静默排队、不丢弃任务。
 * <p>
 * 容器关闭（{@link #destroy()}）时执行器关闭，排队中的任务标记失败并记录日志，不会静默消失。
 */
public class TaskManager implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(TaskManager.class);

    /**
     * 线程池队列容量
     */
    public static final int QUEUE_CAPACITY = 20;

    /**
     * 最大在途（执行中 + 排队中）任务数
     */
    public static final int MAX_IN_FLIGHT = 20;

    /**
     * 最大保留已完成任务数
     */
    private static final int MAX_FINISHED_TASKS = 20;

    private final ExecutorService executor;

    /**
     * 在途任务许可：限制执行中 + 排队中合计不超过 MAX_IN_FLIGHT
     */
    private final Semaphore inFlight = new Semaphore(MAX_IN_FLIGHT);

    /**
     * 是否已关闭。关闭后不再接受新任务
     */
    private final AtomicBoolean shutdown = new AtomicBoolean(false);

    /**
     * 任务索引：任务 id -> 任务，供查询接口使用。
     * <p>
     * {@code submit} 与查询接口并发访问，必须是线程安全的 Map。
     */
    private final Map<String, SyncTask> tasks = new ConcurrentHashMap<>();

    public TaskManager() {
        this(newExecutor());
    }

    public TaskManager(ExecutorService executor) {
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    /**
     * 提交任务。
     * <ul>
     *   <li>无需入池的任务：在调用线程直接执行，提交即终态；失败异常向上抛出</li>
     *   <li>需要入池的任务：占用许可后提交单线程池，在途已满时标记任务失败并抛拒绝异常</li>
     * </ul>
     */
    public void submit(SyncTask task) {
        Objects.requireNonNull(task, "task");
        // 先登记再执行/入池：保证任务一出现，按 id 就一定查得到
        tasks.put(task.getId(), task);
        evictFinishedTasks();

        if (shutdown.get()) {
            task.reject("TaskManager 已关闭，拒绝执行同步任务");
            throw new RejectedExecutionException("TaskManager is shut down, task rejected: " + task.getId());
        }

        if (!task.isPooled()) {
            // 纯切换：无拷贝、无窗口，轻量操作直接在调用线程完成，提交即终态。
            // 失败已由 SyncTask 标记到任务视图上，这里只记日志，不把异常抛给调用方
            try {
                task.execute();
            } catch (Throwable t) {
                log.error("缓存同步失败 id={}", task.getId(), t);
            }
            return;
        }

        if (!inFlight.tryAcquire()) {
            task.reject("同步任务队列已满（最多 " + MAX_IN_FLIGHT + " 个在途任务），任务被拒绝");
            throw new RejectedExecutionException(
                    "sync task queue is full (max " + MAX_IN_FLIGHT + " in flight), task rejected: " + task.getId());
        }
        try {
            executor.execute(new PooledTaskRunner(task));
        } catch (RejectedExecutionException e) {
            inFlight.release();
            task.reject("同步任务队列已满（队列容量 " + QUEUE_CAPACITY + "），任务被拒绝");
            throw e;
        } catch (RuntimeException e) {
            inFlight.release();
            task.reject("提交同步任务失败: " + e.getMessage());
            throw e;
        }
    }

    /**
     * 入池任务的执行包装：执行完归还许可，失败由 {@link SyncTask} 内部标记状态，这里只记日志
     */
    private final class PooledTaskRunner implements Runnable {
        private final SyncTask task;

        private PooledTaskRunner(SyncTask task) {
            this.task = task;
        }

        @Override
        public void run() {
            try {
                task.execute();
            } catch (Throwable t) {
                // 任务状态已由 SyncTask 内部置为 FAILED，这里只记录。
                // 日志里不调用 getCacheName()：一旦日志语句本身抛异常，会漏归还许可
                log.error("缓存同步失败 id={}", task.getId(), t);
            } finally {
                inFlight.release();
            }
        }
    }

    /**
     * 容器销毁时关闭执行器。排队中未开始的任务逐个标记失败并记录日志，不静默丢弃
     */
    @Override
    public void destroy() {
        if (!shutdown.compareAndSet(false, true)) {
            return;
        }
        List<Runnable> neverStarted = executor.shutdownNow();
        for (Runnable runnable : neverStarted) {
            if (runnable instanceof PooledTaskRunner) {
                SyncTask task = ((PooledTaskRunner) runnable).task;
                task.reject("容器关闭，排队中的同步任务未执行");
                inFlight.release();
                log.warn("watchers sync task discarded on shutdown, id={}, cache={}",
                        task.getId(), task.getCacheCamp().getCacheName());
            }
        }
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("watchers sync executor did not terminate within 5 seconds");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 当前在途（执行中 + 排队中）任务数
     */
    public int inFlightCount() {
        return MAX_IN_FLIGHT - inFlight.availablePermits();
    }

    /**
     * 按 id 查询任务；不存在返回 {@code null}。
     * <p>
     * 直接返回对外的 {@link SyncTaskInfo}，调用方无需感知内部的 {@link SyncTask}。
     */
    public SyncTaskInfo getTask(String taskId) {
        if (taskId == null) {
            return null;
        }
        SyncTask task = tasks.get(taskId);
        return task == null ? null : new SyncTaskInfoAdapter(task);
    }

    /**
     * 全量查询任务，按提交时间升序，返回对外视图。
     */
    public List<SyncTaskInfo> listTasks() {
        if (tasks.isEmpty()) {
            return Collections.emptyList();
        }
        List<SyncTask> snapshot = new ArrayList<>(tasks.values());
        snapshot.sort(Comparator.comparingLong(SyncTask::getCreateTime));
        List<SyncTaskInfo> result = new ArrayList<>(snapshot.size());
        for (SyncTask task : snapshot) {
            result.add(new SyncTaskInfoAdapter(task));
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * 淘汰超出上限的已完成任务，保留最近的。
     * <p>
     * 只清理 SUCCESS / FAILED 的任务；排队中与执行中的任务永不淘汰，
     * 否则外部会查不到自己刚提交的任务。
     */
    private void evictFinishedTasks() {
        if (tasks.size() <= MAX_FINISHED_TASKS) {
            return;
        }
        List<SyncTask> finished = new ArrayList<>();
        for (SyncTask task : tasks.values()) {
            SyncTaskStatus status = task.getStatus();
            if (status == SyncTaskStatus.SUCCESS || status == SyncTaskStatus.FAILED) {
                finished.add(task);
            }
        }
        if (finished.isEmpty()) {
            return;
        }
        finished.sort(Comparator.comparingLong(SyncTask::getFinishTime));
        int excess = tasks.size() - MAX_FINISHED_TASKS;
        for (int i = 0; i < finished.size() && i < excess; i++) {
            tasks.remove(finished.get(i).getId());
        }
    }

    private static ExecutorService newExecutor() {
        AtomicInteger sequence = new AtomicInteger();
        ThreadFactory threadFactory = runnable -> {
            Thread worker = new Thread(runnable, "watchers-sync-thread-" + sequence.incrementAndGet());
            // 避免缓存同步直接锁死 jvm 进程，完全异步化
            worker.setDaemon(true);
            return worker;
        };
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
                1,
                1,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY),
                threadFactory,
                // 队满直接抛 RejectedExecutionException，由 submit 捕获后标记任务失败
                new ThreadPoolExecutor.AbortPolicy());
        pool.allowCoreThreadTimeOut(false);
        return pool;
    }
}
