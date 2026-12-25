package com.chenkuan.watchers.copy.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.chenkuan.watchers.SyncTaskInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 任务管理中心
 * 考虑到复杂性与并行时的安全考虑，现在由单线程串行化执行
 */
public class TaskManager {

    private static final Logger log = LoggerFactory.getLogger(TaskManager.class);

    /**
     * 最大只运行有20个任务等待
     */
    private static final int MAX_FINISHED_TASKS = 20;

    private final ExecutorService executor;

    /**
     * 等待的任务，都会放在这里
     */
    private final Queue<SyncTask> taskQueue = new ConcurrentLinkedQueue<>();

    /**
     * 任务索引：任务 id -> 任务，供查询接口使用。
     * <p>
     * {@code submit} 与消费循环并发访问，必须是线程安全的 Map。
     */
    private final Map<String, SyncTask> tasks = new ConcurrentHashMap<>();

    /**
     * 消费循环是否正在运行。
     * <p>
     * 这是<b>实例字段</b>而非静态字段：每个 TaskManager 各自独立消费自己的队列。
     */
    private final AtomicBoolean running = new AtomicBoolean(false);

    /**
     * 保护「启动消费者」的判定区，配合 {@link #running} 做双重校验。
     * <p>
     * 单独用 {@code compareAndSet} 也能保证互斥，但用锁可以把
     * 「判定 running + 设置 running + 提交消费循环」变成原子操作，
     * 避免提交 executor 失败后留下 running=true 的悬空状态。
     */
    private final Object startLock = new Object();

    public TaskManager() {
        this(newExecutor());
    }

    public TaskManager(ExecutorService executor) {
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    /**
     * 提交任务：先入索引再入队，然后确保消费循环已启动。
     */
    public void submit(SyncTask task) {
        Objects.requireNonNull(task, "task");
        // 先登记再入队：保证任务一出现在队列里，按 id 就一定查得到
        tasks.put(task.getId(), task);
        evictFinishedTasks();
        taskQueue.add(task);
        start();
    }

    /**
     * 启动消费循环。
     * <p>
     * 加锁 + 二次校验，保证「永远只有一个消费者」：
     * <ol>
     *     <li>无锁快路径：已在运行直接返回，避免每次提交都竞争锁；</li>
     *     <li>持锁后再校验一次：前一个线程可能刚把 running 置为 true。</li>
     * </ol>
     */
    private void start() {
        if (running.get()) {
            return;
        }
        synchronized (startLock) {
            // 双重保障：拿到锁时可能已被其他线程启动
            if (running.get()) {
                return;
            }
            // 队列已空（任务可能被别的消费者取走了），无需启动
            if (taskQueue.isEmpty()) {
                return;
            }
            running.set(true);
            try {
                executor.execute(this::drain);
            } catch (RuntimeException e) {
                // 提交失败必须复位，否则后续任务永远得不到执行
                running.set(false);
                log.error("启动同步任务消费者失败", e);
                throw e;
            }
        }
    }

    /**
     * 消费循环：持续从队列取任务执行，队列取空后退出。
     */
    private void drain() {
        while (true) {
            SyncTask task = taskQueue.poll();
            if (task == null) {
                running.set(false);
                if (taskQueue.isEmpty()) {
                    return;
                }
                // 有新任务，抢回消费权；抢不到说明已有别的消费者接手
                if (!running.compareAndSet(false, true)) {
                    return;
                }
                continue;
            }
            executeTask(task);
        }
    }

    /**
     * 执行单个任务。
     * <p>
     * 异常必须在此吞掉：{@link SyncTask#execute()} 失败时会先把状态置为
     * {@code FAILED} 再抛出，状态已经记录；若让异常冲出消费循环，
     * 循环会终止且 {@code running} 停留在 true，后续排队的任务将永远不执行。
     */
    private void executeTask(SyncTask task) {
        try {
            task.execute();
        } catch (Throwable t) {
            // 任务状态已由 SyncTask 内部置为 FAILED，这里只记录。
            // 日志里不再调用 getCacheName()：一旦日志语句本身抛异常，
            // 会冲出消费循环导致后续任务永远得不到执行。
            log.error("缓存同步失败 id={}", task.getId(), t);
        }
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
        return Executors.newSingleThreadExecutor(threadFactory);
    }
}
