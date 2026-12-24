package ru.itmo.nemat.chessforge.analysis;

import ru.itmo.nemat.chessforge.game.ImportedGame;

import java.io.IOException;

public interface GameAnalyzer {
    GameAnalysis analyze(ImportedGame game, int depth) throws IOException, InterruptedException;
}
