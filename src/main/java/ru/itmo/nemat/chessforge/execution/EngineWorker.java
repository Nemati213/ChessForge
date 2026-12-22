package ru.itmo.nemat.chessforge.execution;

import ru.itmo.nemat.chessforge.engine.ChessEngine;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;

public class EngineWorker implements Runnable {
    private final BlockingQueue<PositionTask> queue;
    private final ChessEngine engine;

    public EngineWorker(ChessEngine engine, BlockingQueue<PositionTask> queue) {
        this.engine = Objects.requireNonNull(engine);
        this.queue = Objects.requireNonNull(queue);
    }

    @Override
    public void run() {
        try (engine) {
            while (!Thread.currentThread().isInterrupted()) {
                PositionTask task = queue.take();
                if (task.result().isDone()) {
                    continue;
                }
                try {
                    task.result().complete(engine.analyze(task.moves(), task.depth()));
                } catch (IllegalArgumentException e) {
                    task.result().completeExceptionally(e);
                } catch (InterruptedException e) {
                    task.result().completeExceptionally(e);
                    throw e;
                } catch (IOException | RuntimeException e) {
                    task.result().completeExceptionally(e);
                    return;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
