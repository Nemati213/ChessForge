package ru.itmo.nemat.chessforge.analysis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;
import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.engine.EngineFactory;
import ru.itmo.nemat.chessforge.engine.Evaluation;
import ru.itmo.nemat.chessforge.execution.EngineWorkerPool;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

@Timeout(15)
@ExtendWith(MockitoExtension.class)
class ParallelGameAnalyzerTest {
    private static final EngineAnalysis EMPTY = new EngineAnalysis(Optional.empty(), Optional.empty());

    @Mock EngineFactory factory;
    @Mock ChessEngine first;
    @Mock ChessEngine second;

    @Test
    void matchesSequentialReportWhenLaterPositionsFinishFirst(@Mock ChessEngine reference) throws Exception {
        var game = new PgnImporter().parse("1. f3 e5 2. g4 Qh4# 0-1");
        var replies = List.of(reply("e2e4", 30), reply("d7d5", 15), reply("b1c3", 55), reply("d8h4", 900), EMPTY);
        when(reference.analyze(anyList(), eq(10))).thenAnswer(call ->
                replies.get(call.getArgument(0, List.class).size()));
        GameAnalyzer sequential = new SequentialGameAnalyzer(reference);
        var expected = sequential.analyze(game, 10);

        var histories = new ConcurrentLinkedQueue<List<String>>();
        var thirdStarted = new CountDownLatch(1);
        Answer<EngineAnalysis> search = call -> {
            List<String> moves = call.getArgument(0);
            histories.add(moves);
            if (moves.isEmpty() && !thirdStarted.await(5, SECONDS)) {
                throw new IOException("Later positions did not progress");
            }
            if (moves.size() == 2) thirdStarted.countDown();
            return replies.get(moves.size());
        };
        when(first.analyze(anyList(), eq(10))).thenAnswer(search);
        when(second.analyze(anyList(), eq(10))).thenAnswer(search);
        when(factory.create()).thenReturn(first, second);

        try (var pool = EngineWorkerPool.start(2, 1, factory)) {
            GameAnalyzer parallel = new ParallelGameAnalyzer(pool);
            assertThat(parallel.analyze(game, 10)).isEqualTo(expected);
            assertThat(histories).containsExactlyInAnyOrder(game.movesThrough(0), game.movesThrough(1),
                    game.movesThrough(2), game.movesThrough(3), game.movesThrough(4));
        }
    }

    @Test
    void reportsLaterFailureWithoutWaitingForEarlierSearch(@Mock ChessEngine replacement) throws Exception {
        var game = new PgnImporter().parse("1. e4 c5 2. Nf3 1-0");
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var failure = new IOException("Search failed");
        Answer<EngineAnalysis> search = call -> {
            List<String> moves = call.getArgument(0);
            if (moves.isEmpty()) {
                started.countDown();
                release.await();
                return EMPTY;
            }
            started.await();
            throw failure;
        };
        when(first.analyze(anyList(), eq(10))).thenAnswer(search);
        when(second.analyze(anyList(), eq(10))).thenAnswer(search);
        when(factory.create()).thenReturn(first, second, replacement);

        try (var pool = EngineWorkerPool.start(2, 1, factory)) {
            var analyzer = new ParallelGameAnalyzer(pool);
            try {
                assertThatThrownBy(() -> analyzer.analyze(game, 10)).isSameAs(failure);
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void interruptionCancelsQueuedPositionsAndLeavesOtherWorkAlone() throws Exception {
        var game = new PgnImporter().parse("1. e4 1-0");
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(first.analyze(List.of(), 8)).thenAnswer(call -> {
            started.countDown();
            release.await();
            return EMPTY;
        });
        when(factory.create()).thenReturn(first);

        try (var pool = EngineWorkerPool.start(1, 1, factory)) {
            var unrelated = pool.submit(0, List.of(), 8);
            assertThat(started.await(3, SECONDS)).isTrue();
            var analyzer = new ParallelGameAnalyzer(pool);
            var report = new FutureTask<>(() -> analyzer.analyze(game, 10));
            var caller = new Thread(report);
            caller.start();
            try {
                await().atMost(3, SECONDS).until(() -> caller.getState() == Thread.State.WAITING);
                caller.interrupt();
                assertThatThrownBy(() -> report.get(3, SECONDS)).hasCauseInstanceOf(InterruptedException.class);
            } finally {
                caller.interrupt();
                release.countDown();
                caller.join(3000);
            }
            assertThat(unrelated).succeedsWithin(3, SECONDS).isEqualTo(EMPTY);
            assertThat(pool.submit(0, List.of(), 8)).succeedsWithin(3, SECONDS).isEqualTo(EMPTY);
            verify(first, never()).analyze(anyList(), eq(10));
        }
    }

    @Test
    void validatesDepthBeforeSubmissionAndPropagatesPoolRejection() throws Exception {
        var game = new PgnImporter().parse("1. e4 1-0");
        when(factory.create()).thenReturn(first);
        var pool = EngineWorkerPool.start(1, 1, factory);
        var analyzer = new ParallelGameAnalyzer(pool);
        try (pool) {
            assertThatIllegalArgumentException().isThrownBy(() -> analyzer.analyze(game, 0));
            verifyNoInteractions(first);
        }
        assertThatExceptionOfType(RejectedExecutionException.class).isThrownBy(() -> analyzer.analyze(game, 10));
    }

    private static EngineAnalysis reply(String best, int cp) {
        var score = new Evaluation(Evaluation.Type.CP, cp);
        var line = new EngineAnalysis.Line(10, score, List.of(best), OptionalLong.empty());
        return new EngineAnalysis(Optional.of(best), Optional.of(line));
    }
}
