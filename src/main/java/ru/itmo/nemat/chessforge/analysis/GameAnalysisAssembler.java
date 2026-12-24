package ru.itmo.nemat.chessforge.analysis;

import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.engine.Evaluation;
import ru.itmo.nemat.chessforge.game.ImportedGame;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class GameAnalysisAssembler {
    private GameAnalysisAssembler() {}

    static GameAnalysis assemble(ImportedGame game, int depth, List<EngineAnalysis> positions) {
        int plyCount = game.plies().size();
        if (positions.size() != plyCount + 1) {
            throw new IllegalArgumentException("Expected " + (plyCount + 1) + " positions, got " + positions.size());
        }
        var moves = new ArrayList<MoveAnalysis>(plyCount);
        var before = whiteScore(positions.get(0), 0);
        for (int ply = 1; ply <= plyCount; ply++) {
            var played = game.plies().get(ply - 1);
            var position = positions.get(ply - 1);
            var after = whiteScore(positions.get(ply), ply);
            if (after.isEmpty() && played.san().endsWith("#")) {
                after = Optional.of(new Evaluation(Evaluation.Type.MATE, 0));
            }
            var variation = position.line().map(EngineAnalysis.Line::variation).orElse(List.of());
            moves.add(new MoveAnalysis(ply, played, position.bestMove(), before, after, variation));
            before = after;
        }
        return new GameAnalysis(game, depth, moves);
    }

    private static Optional<Evaluation> whiteScore(EngineAnalysis position, int ply) {
        return position.line().map(EngineAnalysis.Line::score)
                .map(score -> ply % 2 == 0 ? score : new Evaluation(score.type(), -score.value()));
    }
}
