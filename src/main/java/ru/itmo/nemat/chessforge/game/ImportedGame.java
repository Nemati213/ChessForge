package ru.itmo.nemat.chessforge.game;

import java.util.List;

public record ImportedGame(String white, String black, String result, String initialFen, List<Ply> plies) {
    public record Ply(String san, String uci, String fenAfter) {}

    public ImportedGame {
        plies = List.copyOf(plies);
    }

    public List<String> movesThrough(int ply) {
        return plies.subList(0, ply).stream().map(Ply::uci).toList();
    }

    public String fenAt(int ply) {
        return ply == 0 ? initialFen : plies.get(ply - 1).fenAfter();
    }
}
