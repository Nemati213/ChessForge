package ru.itmo.nemat.chessforge.execution;

import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;

import static java.util.concurrent.TimeUnit.SECONDS;

final class ConcurrentEngine implements ChessEngine {
    private final CountDownLatch bothSearching;
    private int closes;

    ConcurrentEngine(CountDownLatch bothSearching) {
        this.bothSearching = bothSearching;
    }

    @Override
    public EngineAnalysis analyze(List<String> moves, int depth) throws IOException, InterruptedException {
        bothSearching.countDown();
        if (!bothSearching.await(3, SECONDS)) throw new IOException("Searches did not overlap");
        return new EngineAnalysis(Optional.of(moves.isEmpty() ? "e2e4" : "e7e5"), Optional.empty());
    }

    @Override
    public void close() {
        closes++;
    }

    int closes() {
        return closes;
    }
}
