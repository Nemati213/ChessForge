package ru.itmo.nemat.chessforge.engine;

public record UciEngineOptions(int threads, int hashMb) {
    public UciEngineOptions {
        if (threads < 1 || hashMb < 1) {
            throw new IllegalArgumentException(
                    "Threads and hash must be positive"
            );
        }
    }
}