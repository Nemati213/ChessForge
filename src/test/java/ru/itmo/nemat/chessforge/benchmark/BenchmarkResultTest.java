package ru.itmo.nemat.chessforge.benchmark;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static ru.itmo.nemat.chessforge.benchmark.BenchmarkResult.Mode.PARALLEL;

class BenchmarkResultTest {
    @Test
    void calculatesSecondsAndThroughput() {
        var result = new BenchmarkResult(PARALLEL, 2, 1, 64, 12, 81, 2_500_000_000L);

        assertThat(result.elapsedSeconds()).isEqualTo(2.5);
        assertThat(result.positionsPerSecond()).isEqualTo(32.4);
    }

    @Test
    void rejectsInvalidMeasurement() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                new BenchmarkResult(PARALLEL, 2, 1, 64, 12, 81, 0));
        assertThatIllegalArgumentException().isThrownBy(() ->
                new BenchmarkResult(PARALLEL, 2, 1, 64, 12, 0, 1_000_000_000L));
    }
}
