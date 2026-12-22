package ru.itmo.nemat.chessforge.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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

    private UciEngine start(String mode) throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        String classes = Path.of(FakeEngine.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        return UciEngine.start(List.of(java, "-cp", classes, FakeEngine.class.getName(),
                mode, temp.resolve("pid").toString()), Duration.ofSeconds(3));
    }

    private void assertExited() throws IOException {
        long pid = Long.parseLong(Files.readString(temp.resolve("pid")));
        assertThat(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)).isFalse();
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
}
