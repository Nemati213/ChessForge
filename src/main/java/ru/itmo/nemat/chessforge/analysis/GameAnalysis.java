package ru.itmo.nemat.chessforge.analysis;

import ru.itmo.nemat.chessforge.game.ImportedGame;

import java.util.List;

public record GameAnalysis(ImportedGame game, int depth, List<MoveAnalysis> moves) {
    public GameAnalysis {
        moves = List.copyOf(moves);
    }
}
