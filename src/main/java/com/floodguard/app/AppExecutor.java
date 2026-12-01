package com.floodguard.app;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages a bounded daemon thread pool for background JavaFX tasks and data imports,
 * ensuring clean resource release on application shutdown.
 */
public final class AppExecutor {

    private static final int POOL_SIZE = 4;
    private final AtomicInteger threadCounter = new AtomicInteger(1);
    private volatile ExecutorService executor = createPool();

    private ExecutorService createPool() {
        return Executors.newFixedThreadPool(POOL_SIZE, runnable -> {
            Thread t = new Thread(runnable, "floodguard-worker-" + threadCounter.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
    }

    public synchronized void submit(Runnable task) {
        if (executor.isShutdown()) {
            executor = createPool();
        }
        executor.submit(task);
    }

    public synchronized void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    public boolean isShutdown() {
        return executor.isShutdown();
    }
}
