package ru.itmo.nemat.chessforge.execution;

import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.engine.EngineFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class EngineWorkerPool implements AutoCloseable {
    private final BlockingQueue<PositionTask> queue;
    private final List<Thread> workers = new ArrayList<>();
    private final EngineFactory engineFactory;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicInteger liveWorkers;

    private EngineWorkerPool(int poolSize, int queueCapacity, EngineFactory engineFactory) {
        if (poolSize < 1 || queueCapacity < 1) {
            throw new IllegalArgumentException("Pool size and queue capacity must be positive");
        }
        this.engineFactory = Objects.requireNonNull(engineFactory);
        queue = new ArrayBlockingQueue<>(queueCapacity);
        liveWorkers = new AtomicInteger(poolSize);
    }

    public static EngineWorkerPool start(int poolSize, int queueCapacity, EngineFactory engineFactory)
            throws IOException, InterruptedException {
        var pool = new EngineWorkerPool(poolSize, queueCapacity, engineFactory);
        try {
            for (int i = 0; i < poolSize; i++) {
                pool.startWorker(i);
            }
            return pool;
        } catch (IOException | InterruptedException | RuntimeException | Error failure) {
            pool.close();
            throw failure;
        }
    }

    private void startWorker(int index) throws IOException, InterruptedException {
        var engine = Objects.requireNonNull(engineFactory.create());
        try {
            var thread = new Thread(() -> runWorker(engine), "engine-worker-" + index);
            workers.add(thread);
            thread.start();
        } catch (RuntimeException | Error failure) {
            engine.close();
            throw failure;
        }
    }

    private void runWorker(ChessEngine engine) {
        Throwable failure = null;
        try {
            while (true) {
                new EngineWorker(engine, queue).run();
                if (closed.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }
                engine = Objects.requireNonNull(engineFactory.create());
                if (closed.get()) {
                    engine.close();
                    return;
                }
            }
        } catch (InterruptedException e) {
            failure = e;
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            failure = e;
        } finally {
            if (liveWorkers.decrementAndGet() == 0) {
                stop(new RejectedExecutionException("No engine workers left", failure));
            }
        }
    }

    public int parallelism() {
        return workers.size();
    }

    public CompletableFuture<EngineAnalysis> submit(int positionIndex, List<String> moves, int depth)
            throws InterruptedException {
        if (closed.get()) {
            throw new RejectedExecutionException("Engine pool closed");
        }
        var task = new PositionTask(positionIndex, moves, depth, new CompletableFuture<>());
        if (!queue.offer(task)) {
            if (workers.contains(Thread.currentThread())) {
                throw new RejectedExecutionException("A worker cannot wait for space in its own queue");
            }
            queue.put(task);
        }
        if (closed.get() && queue.remove(task)) {
            throw new RejectedExecutionException("Engine pool closed during submission");
        }
        return task.result();
    }

    private void stop(RejectedExecutionException reason) {
        if (closed.compareAndSet(false, true)) {
            workers.forEach(Thread::interrupt);
            var pending = new ArrayList<PositionTask>();
            queue.drainTo(pending);
            pending.forEach(task -> task.result().completeExceptionally(reason));
        }
    }

    @Override
    public void close() {
        stop(new RejectedExecutionException("Engine pool closed"));
        if (workers.contains(Thread.currentThread())) {
            return;
        }
        boolean interrupted = false;
        for (Thread worker : workers) {
            while (worker.isAlive()) {
                try {
                    worker.join();
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
