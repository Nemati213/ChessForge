package ru.itmo.nemat.chessforge.execution;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.engine.EngineFactory;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

@Timeout(15)
@ExtendWith(MockitoExtension.class)
class EngineWorkerPoolTest {
    private static final EngineAnalysis REPLY = new EngineAnalysis(Optional.of("e7e5"), Optional.empty());

    @Mock EngineFactory factory;
    @Mock ChessEngine engine;

    @Test
    void rejectsInvalidLimitsBeforeCreatingAnyEngine() {
        assertThatIllegalArgumentException().isThrownBy(() -> EngineWorkerPool.start(0, 1, factory));
        assertThatIllegalArgumentException().isThrownBy(() -> EngineWorkerPool.start(1, 0, factory));
        verifyNoInteractions(factory);
    }

    @Test
    void partialStartupFailureClosesPreviouslyStartedEngines() throws Exception {
        var failure = new IOException("Cannot start second engine");
        when(factory.create()).thenReturn(engine).thenThrow(failure);

        assertThatThrownBy(() -> EngineWorkerPool.start(2, 1, factory)).isSameAs(failure);
        verify(factory, times(2)).create();
        verify(engine).close();
    }

    @Test
    void usesBothWorkersAndReusesEnginesAcrossSearches() throws Exception {
        var bothSearching = new CountDownLatch(2);
        var first = new ConcurrentEngine(bothSearching);
        var second = new ConcurrentEngine(bothSearching);
        when(factory.create()).thenReturn(first, second);

        try (var pool = EngineWorkerPool.start(2, 1, factory)) {
            var white = pool.submit(0, List.of(), 10);
            var black = pool.submit(1, List.of("e2e4"), 10);
            assertThat(white.get(5, SECONDS).bestMove()).contains("e2e4");
            assertThat(black.get(5, SECONDS).bestMove()).contains("e7e5");
            assertThat(pool.submit(0, List.of(), 10).get(3, SECONDS).bestMove()).contains("e2e4");
        }

        verify(factory, times(2)).create();
        assertThat(first.closes()).isOne();
        assertThat(second.closes()).isOne();
    }

    @Test
    void replacesBrokenEngineWithoutRetryingFailedTask(@Mock ChessEngine replacement) throws Exception {
        var failure = new IOException("Lost connection");
        when(factory.create()).thenReturn(engine, replacement);
        when(engine.analyze(List.of(), 8)).thenThrow(failure);
        when(replacement.analyze(List.of("e2e4"), 8)).thenReturn(REPLY);

        try (var pool = EngineWorkerPool.start(1, 1, factory)) {
            var failed = pool.submit(0, List.of(), 8);
            var next = pool.submit(1, List.of("e2e4"), 8);
            assertThatThrownBy(() -> failed.get(3, SECONDS)).hasCause(failure);
            assertThat(next).succeedsWithin(3, SECONDS).isEqualTo(REPLY);
        }

        verify(factory, times(2)).create();
        verify(engine).analyze(List.of(), 8);
        verify(engine).close();
        verify(replacement, never()).analyze(List.of(), 8);
        verify(replacement).close();
    }

    @Test
    void lossOfLastWorkerFailsQueuedTasksAndRejectsNewOnes() throws Exception {
        var release = new CountDownLatch(1);
        var lost = new IOException("Lost connection");
        var restart = new IOException("Cannot restart");
        when(factory.create()).thenReturn(engine).thenThrow(restart);
        when(engine.analyze(List.of(), 8)).thenAnswer(call -> {
            release.await();
            throw lost;
        });

        try (var pool = EngineWorkerPool.start(1, 2, factory)) {
            var failed = pool.submit(0, List.of(), 8);
            var pending = pool.submit(1, List.of("e2e4"), 8);
            release.countDown();

            assertThatThrownBy(() -> failed.get(3, SECONDS)).hasCause(lost);
            assertThatThrownBy(() -> pending.get(3, SECONDS))
                    .hasCauseInstanceOf(RejectedExecutionException.class).hasRootCause(restart);
            assertThatExceptionOfType(RejectedExecutionException.class)
                    .isThrownBy(() -> pool.submit(0, List.of(), 8));
        }
    }

    @Test
    void completionCallbackCannotBlockTheOnlyWorkerOnItsOwnFullQueue() throws Exception {
        var release = new CountDownLatch(1);
        when(engine.analyze(List.of(), 8)).thenAnswer(call -> {
            release.await();
            return REPLY;
        });
        when(engine.analyze(List.of("e2e4"), 8)).thenReturn(REPLY);

        try (var pool = EngineWorkerPool.start(1, 1, () -> engine)) {
            var first = pool.submit(0, List.of(), 8);
            var queued = pool.submit(1, List.of("e2e4"), 8);
            var callback = first.thenRun(() -> assertThatExceptionOfType(RejectedExecutionException.class)
                    .isThrownBy(() -> pool.submit(0, List.of(), 8)));
            release.countDown();

            assertThat(callback).succeedsWithin(3, SECONDS);
            assertThat(queued).succeedsWithin(3, SECONDS).isEqualTo(REPLY);
        }
    }

    @Test
    void shutdownReleasesBlockedProducerAndCompletesOutstandingFutures() throws Exception {
        var started = new CountDownLatch(1);
        when(engine.analyze(List.of(), 8)).thenAnswer(call -> {
            started.countDown();
            new CountDownLatch(1).await();
            throw new AssertionError();
        });

        try (var pool = EngineWorkerPool.start(1, 1, () -> engine)) {
            var active = pool.submit(0, List.of(), 8);
            assertThat(started.await(3, SECONDS)).isTrue();
            var queued = pool.submit(0, List.of(), 8);
            var producer = new FutureTask<>(() -> pool.submit(0, List.of(), 8));
            var thread = new Thread(producer);
            thread.start();
            try {
                await().atMost(3, SECONDS).until(() -> thread.getState() == Thread.State.WAITING);
                pool.close();

                assertThatThrownBy(() -> active.get(3, SECONDS)).hasCauseInstanceOf(InterruptedException.class);
                assertThatThrownBy(() -> queued.get(3, SECONDS)).hasCauseInstanceOf(RejectedExecutionException.class);
                assertThatThrownBy(() -> producer.get(3, SECONDS)).hasCauseInstanceOf(RejectedExecutionException.class);
                assertThatExceptionOfType(RejectedExecutionException.class)
                        .isThrownBy(() -> pool.submit(0, List.of(), 8));
            } finally {
                thread.interrupt();
                thread.join(3000);
            }
        }
        verify(engine).close();
    }
}
