package ru.itmo.nemat.chessforge.benchmark;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.itmo.nemat.chessforge.analysis.SequentialGameAnalyzer;
import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.engine.UciEngineOptions;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.itmo.nemat.chessforge.benchmark.BenchmarkResult.Mode.SEQUENTIAL;

@ExtendWith(MockitoExtension.class)
class BenchmarkRunnerTest {
    @Mock ChessEngine engine;

    @Test
    void measuresEntireGameAndRetainsConfiguration() throws Exception {
        var game = new PgnImporter().parse("1. e4 e5 1/2-1/2");
        var empty = new EngineAnalysis(Optional.empty(), Optional.empty());
        when(engine.analyze(anyList(), eq(10))).thenReturn(empty);

        var result = new BenchmarkRunner().measure(new SequentialGameAnalyzer(engine), game, 10,
                SEQUENTIAL, 1, new UciEngineOptions(2, 64));

        assertThat(result.mode()).isEqualTo(SEQUENTIAL);
        assertThat(result.workers()).isOne();
        assertThat(result.threads()).isEqualTo(2);
        assertThat(result.hashMb()).isEqualTo(64);
        assertThat(result.depth()).isEqualTo(10);
        assertThat(result.positions()).isEqualTo(3);
        assertThat(result.elapsedNanos()).isPositive();
        assertThat(result.positionsPerSecond()).isPositive();
        verify(engine).analyze(List.of(), 10);
        verify(engine).analyze(List.of("e2e4"), 10);
        verify(engine).analyze(List.of("e2e4", "e7e5"), 10);
        verifyNoMoreInteractions(engine);
    }

    @Test
    void propagatesAnalysisFailure() throws Exception {
        var game = new PgnImporter().parse("1. e4 1-0");
        var failure = new IOException("Search failed");
        when(engine.analyze(List.of(), 10)).thenThrow(failure);

        assertThatThrownBy(() -> new BenchmarkRunner().measure(new SequentialGameAnalyzer(engine), game, 10,
                SEQUENTIAL, 1, new UciEngineOptions(1, 64))).isSameAs(failure);
        verify(engine).analyze(List.of(), 10);
        verifyNoMoreInteractions(engine);
    }

    @Test
    void rejectsInvalidConfigurationBeforeAnalysis() {
        var game = new PgnImporter().parse("1. e4 1-0");
        var runner = new BenchmarkRunner();
        var analyzer = new SequentialGameAnalyzer(engine);
        var options = new UciEngineOptions(1, 64);

        assertThatIllegalArgumentException().isThrownBy(() ->
                runner.measure(analyzer, game, 10, SEQUENTIAL, 2, options));
        assertThatIllegalArgumentException().isThrownBy(() ->
                runner.measure(analyzer, game, 0, SEQUENTIAL, 1, options));
        verifyNoInteractions(engine);
    }

    @Test
    void rejectsExcessiveSearchThreadsBeforeStartingProcesses() {
        String workers = Integer.toString(Runtime.getRuntime().availableProcessors() + 1);
        assertThatIllegalArgumentException().isThrownBy(() -> BenchmarkRunner.main(
                new String[]{"unused.pgn", "parallel", "10", workers, "1", "64"}))
                .withMessageContaining("search threads");
    }
}
