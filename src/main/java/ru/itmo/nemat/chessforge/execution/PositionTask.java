package ru.itmo.nemat.chessforge.execution;

import ru.itmo.nemat.chessforge.engine.EngineAnalysis;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

public record PositionTask(
        int positionIndex,
        List<String> moves,
        int depth,
        CompletableFuture<EngineAnalysis> result
) {
    public PositionTask {
        moves = List.copyOf(moves);
        Objects.requireNonNull(result);
    }
}
