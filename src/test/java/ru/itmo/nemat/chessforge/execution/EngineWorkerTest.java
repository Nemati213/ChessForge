package ru.itmo.nemat.chessforge.execution;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

@Timeout(15)
@ExtendWith(MockitoExtension.class)
class EngineWorkerTest {
    private final ArrayBlockingQueue<PositionTask> queue = new ArrayBlockingQueue<>(4);
    private final List<Thread> workers = new ArrayList<>();
    @Mock ChessEngine engine;

    private Thread start(ChessEngine engine) {
        var thread = new Thread(new EngineWorker(engine, queue));
        workers.add(thread);
        thread.start();
        return thread;
    }

    private PositionTask submit(List<String> moves, int depth) {
        var task = new PositionTask(moves.size(), moves, depth, new CompletableFuture<>());
        queue.add(task);
        return task;
    }

    @AfterEach
    void stopWorkers() throws InterruptedException {
        workers.forEach(Thread::interrupt);
        for (Thread worker : workers) {
            worker.join(3000);
            assertThat(worker.isAlive()).isFalse();
        }
    }

    @Test
    void workersShareTheQueueAndAnalyzeDistinctPositionsConcurrently() throws Exception {
        var bothStarted = new CountDownLatch(2);
        var history = new ArrayList<>(List.of("e2e4"));
        var white = submit(List.of(), 8);
        var black = submit(history, 8);
        history.clear();

        start(new ConcurrentEngine(bothStarted));
        start(new ConcurrentEngine(bothStarted));

        assertThat(white.result().get(5, SECONDS).bestMove()).contains("e2e4");
        assertThat(black.result().get(5, SECONDS).bestMove()).contains("e7e5");
    }

    @Test
    void invalidTaskDoesNotStopWorkerAndIdleWorkerCanBeInterrupted() throws Exception {
        var expected = new EngineAnalysis(Optional.of("e2e4"), Optional.empty());
        when(engine.analyze(List.of(), 0)).thenThrow(new IllegalArgumentException("Invalid depth"));
        when(engine.analyze(List.of(), 8)).thenReturn(expected);
        var worker = start(engine);

        var invalid = submit(List.of(), 0);
        assertThatThrownBy(() -> invalid.result().get(3, SECONDS)).hasCauseInstanceOf(IllegalArgumentException.class);
        assertThat(submit(List.of(), 8).result()).succeedsWithin(3, SECONDS).isEqualTo(expected);

        await().atMost(3, SECONDS).until(() -> worker.getState() == Thread.State.WAITING);
        worker.interrupt();
        await().atMost(3, SECONDS).until(() -> !worker.isAlive());
        verify(engine).close();
    }

    @Test
    void interruptionDuringSearchCompletesCurrentFutureAndClosesEngine() throws Exception {
        var started = new CountDownLatch(1);
        when(engine.analyze(List.of(), 8)).thenAnswer(call -> {
            started.countDown();
            new CountDownLatch(1).await();
            throw new AssertionError();
        });
        var task = submit(List.of(), 8);
        var worker = start(engine);
        assertThat(started.await(3, SECONDS)).isTrue();
        worker.interrupt();

        assertThatThrownBy(() -> task.result().get(3, SECONDS)).hasCauseInstanceOf(InterruptedException.class);
        await().atMost(3, SECONDS).until(() -> !worker.isAlive());
        verify(engine).close();
    }

    @Test
    void brokenEngineFailsOnlyItsOwnTaskAndStops() throws Exception {
        var failure = new IOException("Engine exited");
        when(engine.analyze(List.of(), 8)).thenThrow(failure);
        var cancelled = submit(List.of(), 8);
        cancelled.result().cancel(false);
        var failed = submit(List.of(), 8);
        var pending = submit(List.of("e2e4"), 8);
        var worker = start(engine);

        assertThatThrownBy(() -> failed.result().get(3, SECONDS)).hasCause(failure);
        await().atMost(3, SECONDS).until(() -> !worker.isAlive());
        verify(engine).analyze(List.of(), 8);
        verify(engine).close();
        assertThat(queue).containsExactly(pending);
    }
}
