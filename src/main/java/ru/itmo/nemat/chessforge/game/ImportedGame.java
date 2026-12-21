package ru.itmo.nemat.chessforge.game;

import com.github.bhlangonijr.chesslib.Side;
import com.github.bhlangonijr.chesslib.move.Move;
import com.github.bhlangonijr.chesslib.move.MoveList;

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

    public String sanAt(int ply, String uci) {
        var line = new MoveList(fenAt(ply));
        line.add(new Move(uci, ply % 2 == 0 ? Side.WHITE : Side.BLACK));
        return line.toSanArray()[0];
    }
}
