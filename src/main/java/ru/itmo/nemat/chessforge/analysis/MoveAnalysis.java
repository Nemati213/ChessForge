package ru.itmo.nemat.chessforge.analysis;

import ru.itmo.nemat.chessforge.engine.Evaluation;
import ru.itmo.nemat.chessforge.game.ImportedGame;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

public record MoveAnalysis(int ply, ImportedGame.Ply played, Optional<String> bestMove,
                           Optional<Evaluation> before, Optional<Evaluation> after,
                           List<String> variation) {
    public MoveAnalysis {
        variation = List.copyOf(variation);
    }

    public boolean whitePlayed() {
        return ply % 2 == 1;
    }

    public OptionalInt centipawnLoss() {
        if (before.isEmpty() || after.isEmpty() || before.get().type() != Evaluation.Type.CP
                || after.get().type() != Evaluation.Type.CP) {
            return OptionalInt.empty();
        }
        int change = after.get().value() - before.get().value();
        return OptionalInt.of(Math.max(0, whitePlayed() ? -change : change));
    }

    public MoveClassification classification() {
        return MoveClassifier.classify(this);
    }
}
