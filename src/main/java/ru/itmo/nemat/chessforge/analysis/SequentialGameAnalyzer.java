package ru.itmo.nemat.chessforge.analysis;

import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.game.ImportedGame;

import java.io.IOException;
import java.util.ArrayList;

public final class SequentialGameAnalyzer implements GameAnalyzer {
    private final ChessEngine engine;

    public SequentialGameAnalyzer(ChessEngine engine) {
        this.engine = engine;
    }

    @Override
    public GameAnalysis analyze(ImportedGame game, int depth) throws IOException, InterruptedException {
        if (depth < 1) {
            throw new IllegalArgumentException("Expected a positive depth");
        }
        var history = game.movesThrough(game.plies().size());
        var positions = new ArrayList<EngineAnalysis>(history.size() + 1);
        for (int ply = 0; ply <= history.size(); ply++) {
            positions.add(engine.analyze(history.subList(0, ply), depth));
        }
        return GameAnalysisAssembler.assemble(game, depth, positions);
    }
}
