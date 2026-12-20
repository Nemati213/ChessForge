package ru.itmo.nemat.chessforge.engine;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

public record EngineAnalysis(Optional<String> bestMove, Optional<Line> line) {
    public record Line(int depth, Evaluation score, List<String> variation, OptionalLong timeMillis) {
        public Line {
            variation = List.copyOf(variation);
        }
    }
}
