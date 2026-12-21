package ru.itmo.nemat.chessforge.analysis;

import ru.itmo.nemat.chessforge.engine.Evaluation;

import static ru.itmo.nemat.chessforge.analysis.MoveClassification.*;

final class MoveClassifier {
    private MoveClassifier() {}

    static MoveClassification classify(MoveAnalysis move) {
        if (move.bestMove().filter(move.played().uci()::equals).isPresent()) {
            return BEST;
        }
        if (move.before().isEmpty() || move.after().isEmpty()) {
            return UNCLASSIFIED;
        }
        var loss = move.centipawnLoss();
        if (loss.isPresent()) {
            int cp = loss.getAsInt();
            if (cp <= 20) return EXCELLENT;
            if (cp <= 50) return GOOD;
            if (cp <= 100) return INACCURACY;
            if (cp <= 200) return MISTAKE;
            return BLUNDER;
        }
        Evaluation before = move.before().get();
        Evaluation after = move.after().get();
        if (after.type() == Evaluation.Type.MATE) {
            if (after.value() == 0 || (after.value() > 0) == move.whitePlayed()) {
                return EXCELLENT;
            }
            boolean alreadyLosing = before.type() == Evaluation.Type.MATE
                    && (before.value() > 0) != move.whitePlayed();
            return alreadyLosing ? UNCLASSIFIED : BLUNDER;
        }
        return UNCLASSIFIED;
    }
}
