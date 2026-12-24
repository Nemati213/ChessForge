package ru.itmo.nemat.chessforge.benchmark;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.itmo.nemat.chessforge.benchmark.BenchmarkSeries.Configuration;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;
import static ru.itmo.nemat.chessforge.benchmark.BenchmarkResult.Mode.*;

class BenchmarkSeriesTest {
    private static BenchmarkResult result(Configuration config, int seconds) {
        return new BenchmarkResult(config.mode(), config.workers(), 1, 64, 12, 81, seconds * 1_000_000_000L);
    }

    @Test
    void excludesWarmupsAndPreservesRawMeasurementsInCsv() throws Exception {
        var series = BenchmarkSeries.parse("parallel", "2", 1, 3);
        var seconds = List.of(20, 3, 5, 1).iterator();
        var csv = new StringWriter();
        var results = series.run(config -> result(config, seconds.next()), csv, "games/a,\"b\".pgn");

        assertThat(seconds.hasNext()).isFalse();
        assertThat(results).extracting(BenchmarkResult::elapsedSeconds).containsExactly(3.0, 5.0, 1.0);
        assertThat(csv.toString().lines().toList()).containsExactly(
                "pgn,warmups,round,mode,workers,threads,hashMb,depth,positions,elapsedNanos,positionsPerSecond",
                "\"games/a,\"\"b\"\".pgn\",1,1,PARALLEL,2,1,64,12,81,3000000000,27.000000",
                "\"games/a,\"\"b\"\".pgn\",1,2,PARALLEL,2,1,64,12,81,5000000000,16.200000",
                "\"games/a,\"\"b\"\".pgn\",1,3,PARALLEL,2,1,64,12,81,1000000000,81.000000");
        assertThat(series.summary(results)).contains("medianSeconds=3.000000", "min=1.000000", "max=5.000000")
                .doesNotContain("speedup");
    }

    @Test
    void rotatesOrderAndComparesEvenMediansAgainstSequentialAnalysis() throws Exception {
        var series = BenchmarkSeries.parse("compare", "1,4", 0, 2);
        var sequential = new Configuration(SEQUENTIAL, 1);
        var one = new Configuration(PARALLEL, 1);
        var four = new Configuration(PARALLEL, 4);
        var calls = new ArrayList<Configuration>();
        var seconds = List.of(7, 9, 3, 11, 1, 5).iterator();
        var results = series.run(config -> {
            calls.add(config);
            return result(config, seconds.next());
        }, new StringWriter(), "game.pgn");

        assertThat(calls).containsExactly(sequential, one, four, one, four, sequential);
        assertThat(series.summary(results)).contains(
                "mode=SEQUENTIAL workers=1 medianSeconds=6.000000",
                "mode=PARALLEL workers=1 medianSeconds=10.000000",
                "mode=PARALLEL workers=4 medianSeconds=2.000000",
                "speedup=3.000x efficiency=75.0%");
    }

    @Test
    void stopsOnFailureAndRetainsOnlyCompletedRows() {
        var series = BenchmarkSeries.parse("sequential", "1", 0, 3);
        var calls = new AtomicInteger();
        var csv = new StringWriter();
        var failure = new IOException("Engine exited");
        assertThatThrownBy(() -> series.run(config -> {
            if (calls.incrementAndGet() == 2) throw failure;
            return result(config, 1);
        }, csv, "test.pgn")).isSameAs(failure);
        assertThat(calls.get()).isEqualTo(2);
        assertThat(csv.toString().lines().count()).isEqualTo(2);
    }

    @Test
    void interruptionDuringWarmupStopsBeforeMeasurements() {
        var series = BenchmarkSeries.parse("sequential", "1", 1, 2);
        var csv = new StringWriter();
        assertThatExceptionOfType(InterruptedException.class).isThrownBy(() -> series.run(config -> {
            throw new InterruptedException();
        }, csv, "test.pgn"));
        assertThat(csv.toString().lines().count()).isOne();
    }

    @ParameterizedTest
    @CsvSource({"1,-1,1", "1,0,0", "0,1,1", "'2,2',1,1", "'1,',0,1"})
    void rejectsInvalidSeries(String workers, int warmups, int repetitions) {
        assertThatIllegalArgumentException().isThrownBy(() ->
                BenchmarkSeries.parse("compare", workers, warmups, repetitions));
    }

    @Test
    void neverOverwritesExistingFile(@TempDir Path temp) throws Exception {
        var output = Files.writeString(temp.resolve("existing.csv"), "previous results");
        var args = new String[]{"examples/fools-mate.pgn", "sequential", "8", "1", "1", "1", "0", "1",
                output.toString()};
        assertThatExceptionOfType(FileAlreadyExistsException.class).isThrownBy(() -> BenchmarkRunner.main(args));
        assertThat(Files.readString(output)).isEqualTo("previous results");
    }
}
