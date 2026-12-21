package ru.itmo.nemat.chessforge.analysis;

import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.engine.Evaluation;
import ru.itmo.nemat.chessforge.game.ImportedGame;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class GameAnalyzer {
    private final ChessEngine engine;

    public GameAnalyzer(ChessEngine engine) {
        this.engine = engine;
    }

    public GameAnalysis analyze(ImportedGame game, int depth) throws IOException, InterruptedException {
        if (depth < 1) {
            throw new IllegalArgumentException("Expected a positive depth");
        }
        var moves = new ArrayList<MoveAnalysis>(game.plies().size());
        var history = game.movesThrough(game.plies().size());
        var position = engine.analyze(List.of(), depth);
        var before = whiteScore(position, 0);

        for (int ply = 1; ply <= history.size(); ply++) {
            var played = game.plies().get(ply - 1);
            var next = engine.analyze(history.subList(0, ply), depth);
            var after = whiteScore(next, ply);
            if (after.isEmpty() && played.san().endsWith("#")) {
                after = Optional.of(new Evaluation(Evaluation.Type.MATE, 0));
            }
            var variation = position.line().map(EngineAnalysis.Line::variation).orElse(List.of());
            moves.add(new MoveAnalysis(ply, played, position.bestMove(), before, after, variation));
            position = next;
            before = after;
        }
        return new GameAnalysis(game, depth, moves);
    }

    private static Optional<Evaluation> whiteScore(EngineAnalysis position, int ply) {
        return position.line().map(EngineAnalysis.Line::score)
                .map(score -> ply % 2 == 0 ? score : new Evaluation(score.type(), -score.value()));
    }
}
