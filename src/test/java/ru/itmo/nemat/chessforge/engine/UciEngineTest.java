package ru.itmo.nemat.chessforge.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.*;

class UciEngineTest {
    @TempDir Path temp;

    private List<String> command(String mode) throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        String classes = Path.of(FakeEngine.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        return List.of(java, "-cp", classes, FakeEngine.class.getName(), mode, temp.resolve("pid").toString());
    }

    private UciEngine start(String mode) throws Exception {
        return UciEngine.start(command(mode), Duration.ofSeconds(3));
    }

    private UciEngine start(String mode, UciEngineOptions options) throws Exception {
        return UciEngine.start(command(mode), Duration.ofSeconds(3), options);
    }

    private void assertExited() throws IOException {
        long pid = Long.parseLong(Files.readString(temp.resolve("pid")));
        assertThat(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"1, 1", "3, 64", "8, 256"})
    void appliesResourceOptionsBeforeSearch(int threads, int hashMb) throws Exception {
        try (var engine = start("ok", new UciEngineOptions(threads, hashMb))) {
            assertThat(engine.analyze(List.of(), 8).bestMove()).contains("e2e4");
            assertThat(engine.analyze(List.of("e2e4"), 8).bestMove()).contains("e7e5");
        }
        assertExited();
        assertThat(Files.readAllLines(temp.resolve("commands"))).containsExactly(
                "uci", "setoption name Threads value " + threads, "setoption name Hash value " + hashMb,
                "ucinewgame", "isready", "position startpos", "go depth 8",
                "position startpos moves e2e4", "go depth 8", "quit");
    }

    @Test
    void startsEngineWithoutResourceOptionsUsingItsDefaults() throws Exception {
        try (var engine = start("plain")) {
            assertThat(engine.analyze(List.of(), 8).bestMove()).contains("e2e4");
        }
        assertExited();
        assertThat(Files.readAllLines(temp.resolve("commands"))).containsExactly(
                "uci", "ucinewgame", "isready", "position startpos", "go depth 8", "quit");
    }

    @ParameterizedTest
    @CsvSource({"9, 64, Threads", "2, 257, Hash"})
    void rejectsResourceOptionsOutsideAdvertisedRange(int threads, int hashMb, String name) throws Exception {
        assertThatIOException().isThrownBy(() -> start("ok", new UciEngineOptions(threads, hashMb)))
                .withMessageContaining(name);
        assertExited();
        assertThat(Files.readAllLines(temp.resolve("commands"))).containsExactly("uci");
    }

    @Test
    void rejectsUnsupportedResourceOptionAndClosesProcess() throws Exception {
        assertThatIOException().isThrownBy(() -> start("missing-hash", new UciEngineOptions(2, 64)))
                .withMessageContaining("Hash");
        assertExited();
        assertThat(Files.readAllLines(temp.resolve("commands"))).containsExactly("uci");
    }

    @Test
    void rejectsNullOptionsBeforeSpawningProcess() throws Exception {
        assertThatNullPointerException().isThrownBy(() -> start("ok", null));
        assertThat(temp.resolve("pid")).doesNotExist();
    }

    @Test
    void readinessTimeoutAfterConfigurationClosesProcess() throws Exception {
        assertThatIOException().isThrownBy(() -> start("hang-ready", new UciEngineOptions(2, 64)))
                .withCauseInstanceOf(TimeoutException.class);
        assertExited();
        assertThat(Files.readAllLines(temp.resolve("commands"))).containsExactly(
                "uci", "setoption name Threads value 2", "setoption name Hash value 64", "ucinewgame", "isready");
    }

    @Test
    void rejectsInvalidInputAndClosesIdempotently() throws Exception {
        var engine = start("ok");
        try (engine) {
            assertThatIllegalArgumentException().isThrownBy(() -> engine.analyze(List.of("e2e4\nquit"), 8));
            assertThatIllegalArgumentException().isThrownBy(() -> engine.analyze(List.of(), 0));
            assertThat(engine.analyze(List.of(), 8).bestMove()).contains("e2e4");
        }
        engine.close();
        assertExited();
        assertThatIllegalStateException().isThrownBy(() -> engine.analyze(List.of(), 8));
    }

    @Test
    void concurrentCallsNeverMixPositions() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try (var engine = start("ok")) {
            for (int i = 0; i < 10; i++) {
                var white = pool.submit(() -> engine.analyze(List.of(), 8));
                var black = pool.submit(() -> engine.analyze(List.of("e2e4"), 8));
                assertThat(white.get(5, SECONDS).bestMove()).contains("e2e4");
                assertThat(black.get(5, SECONDS).bestMove()).contains("e7e5");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void reportsEarlyExitDuringHandshake() throws IOException {
        assertThatExceptionOfType(EOFException.class).isThrownBy(() -> start("exit"));
        assertExited();
    }

    @Test
    void hungSearchKillsTheProcessAndInvalidatesTheSession() throws Exception {
        try (var engine = start("hang")) {
            assertThatExceptionOfType(IOException.class).isThrownBy(() -> engine.analyze(List.of(), 8))
                    .withCauseInstanceOf(TimeoutException.class);
            assertExited();
            assertThatIllegalStateException().isThrownBy(() -> engine.analyze(List.of(), 8));
        }
    }

    @Test
    void resetsEngineAndAllowsFurtherSearches() throws Exception {
        try (var engine = start("ok", new UciEngineOptions(2, 64))) {
            assertThat(engine.analyze(List.of(), 8).bestMove()).contains("e2e4");

            engine.reset();

            assertThat(engine.analyze(List.of("e2e4"), 8).bestMove()).contains("e7e5");
        }
        assertExited();
        assertThat(Files.readAllLines(temp.resolve("commands"))).containsExactly(
                "uci", "setoption name Threads value 2", "setoption name Hash value 64",
                "ucinewgame", "isready", "position startpos", "go depth 8",
                "ucinewgame", "isready", "position startpos moves e2e4", "go depth 8", "quit");
    }

    @Test
    void rejectsResetAfterClose() throws Exception {
        var engine = start("ok");
        engine.close();

        assertThatIllegalStateException().isThrownBy(engine::reset);
        assertExited();
        assertThat(Files.readAllLines(temp.resolve("commands"))).containsExactly(
                "uci", "ucinewgame", "isready", "quit");
    }

    @Test
    void resetTimeoutKillsProcessAndInvalidatesSession() throws Exception {
        try (var engine = start("hang-reset")) {
            assertThat(engine.analyze(List.of(), 8).bestMove()).contains("e2e4");

            assertThatIOException().isThrownBy(engine::reset)
                    .withCauseInstanceOf(TimeoutException.class);

            assertExited();
            assertThatIllegalStateException().isThrownBy(engine::reset);
            assertThatIllegalStateException().isThrownBy(() -> engine.analyze(List.of(), 8));
        }
        assertThat(Files.readAllLines(temp.resolve("commands"))).containsExactly(
                "uci", "ucinewgame", "isready", "position startpos", "go depth 8",
                "ucinewgame", "isready");
    }
}
