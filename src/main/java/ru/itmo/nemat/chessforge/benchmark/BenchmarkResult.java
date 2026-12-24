package ru.itmo.nemat.chessforge.benchmark;

public record BenchmarkResult(Mode mode, int workers, int threads, int hashMb,
                              int depth, int positions, long elapsedNanos) {
    public enum Mode {
        SEQUENTIAL, PARALLEL
    }

    public BenchmarkResult {
        if (positions < 1 || elapsedNanos < 1) {
            throw new IllegalArgumentException("Expected a positive position count and elapsed time");
        }
    }

    public double elapsedSeconds() {
        return elapsedNanos / 1_000_000_000.0;
    }

    public double positionsPerSecond() {
        return positions / elapsedSeconds();
    }
}
