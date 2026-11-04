package com.chenkuan.watchers.copy.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 任务管理中心
 * @author kuan
 */
public class TaskManager {

    private static final Logger log = LoggerFactory.getLogger(TaskManager.class);

    private final AtomicBoolean work = new AtomicBoolean(false);
    private final Queue<SyncTask> queue = new ConcurrentLinkedQueue<>();

    public void submit(SyncTask task) {
        queue.offer(task);
        wakeUp();
    }

    //唤醒逻辑始终幂等
    private void wakeUp() {
        if (work.compareAndSet(false, true)) {
            Thread worker = new Thread(this::drain, "watchers-sync-thread");
            //避免缓存同步直接锁死jvm进程，完全异步化
            worker.setDaemon(true);
            worker.start();
        }
    }

    private void drain() {
        try {
            while (true) {
                SyncTask task = queue.poll();
                if (task == null) {
                    break;
                }
                try {
                    task.execute();
                } catch (Throwable t) {
                    log.error("缓存同步失败 id={}", task.getId(), t);
                }
            }
        } finally {
            work.set(false);
            //此处可以加锁，但是略微并发问题可以解决，如果任务不处理，可用api主动拉起
            if (!queue.isEmpty()) {
                wakeUp();
            }
        }
    }
}
