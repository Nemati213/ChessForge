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

import static org.junit.jupiter.api.Assertions.*;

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
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false));
    }

    @Test
    void rejectsInvalidInputAndClosesIdempotently() throws Exception {
        var engine = start("ok");
        try (engine) {
            assertThrows(IllegalArgumentException.class, () -> engine.analyze(List.of("e2e4\nquit"), 8));
            assertThrows(IllegalArgumentException.class, () -> engine.analyze(List.of(), 0));
            assertEquals("e2e4", engine.analyze(List.of(), 8).bestMove().orElseThrow());
        }
        engine.close();
        assertExited();
        assertThrows(IllegalStateException.class, () -> engine.analyze(List.of(), 8));
    }

    @Test
    void concurrentCallsNeverMixPositions() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try (var engine = start("ok")) {
            for (int i = 0; i < 10; i++) {
                var white = pool.submit(() -> engine.analyze(List.of(), 8));
                var black = pool.submit(() -> engine.analyze(List.of("e2e4"), 8));
                assertEquals("e2e4", white.get().bestMove().orElseThrow());
                assertEquals("e7e5", black.get().bestMove().orElseThrow());
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void reportsEarlyExitDuringHandshake() throws IOException {
        assertThrows(EOFException.class, () -> start("exit"));
        assertExited();
    }

    @Test
    void hungSearchKillsTheProcessAndInvalidatesTheSession() throws Exception {
        try (var engine = start("hang")) {
            var error = assertThrows(IOException.class, () -> engine.analyze(List.of(), 8));
            assertInstanceOf(TimeoutException.class, error.getCause());
            assertExited();
            assertThrows(IllegalStateException.class, () -> engine.analyze(List.of(), 8));
        }
    }
}
