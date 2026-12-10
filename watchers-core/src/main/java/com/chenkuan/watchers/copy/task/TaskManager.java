package com.chenkuan.watchers.copy.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 任务管理中心：单线程串行执行同步任务，避免自定义队列唤醒竞态。
 *
 * @author kuan
 */
public class TaskManager {

    private static final Logger log = LoggerFactory.getLogger(TaskManager.class);

    private final ExecutorService executor;

    public TaskManager() {
        this(newExecutor());
    }

    public TaskManager(ExecutorService executor) {
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    public void submit(SyncTask task) {
        Objects.requireNonNull(task, "task");
        executor.execute(() -> {
            try {
                task.execute();
            } catch (Throwable t) {
                log.error("缓存同步失败 id={}", task.getId(), t);
            }
        });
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
