package ru.itmo.nemat.chessforge.game;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.game.Game;
import com.github.bhlangonijr.chesslib.pgn.GameLoader;

import java.util.ArrayList;
import java.util.Objects;
import java.util.regex.Pattern;

public final class PgnImporter {
    private static final Pattern END = Pattern.compile("(?:^|\\s)(1-0|0-1|1/2-1/2)\\z");
    private static final Pattern RESULT_TAG = Pattern.compile("(?im)^\\s*\\[Result\\s+\"([^\"]*)\"\\s*]");

    public ImportedGame parse(String pgn) {
        String text = pgn.replaceFirst("^\uFEFF", "").strip();
        var end = END.matcher(text);
        if (!end.find()) {
            throw new IllegalArgumentException("Expected a finished game ending in 1-0, 0-1 or 1/2-1/2");
        }
        String result = end.group(1);
        var header = RESULT_TAG.matcher(text);
        if (header.find() && !result.equals(header.group(1))) {
            throw new IllegalArgumentException("PGN result tag and movetext disagree");
        }
        var lines = text.lines().iterator();
        Game game;
        try {
            game = GameLoader.loadNextGame(lines);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Cannot parse PGN moves", e);
        }
        if (game == null || game.getHalfMoves().isEmpty() || lines.hasNext()) {
            throw new IllegalArgumentException("Expected one game with moves");
        }
        if (game.getProperty() != null) {
            String variant = game.getProperty().getOrDefault("Variant", "Standard");
            if (!variant.equalsIgnoreCase("Standard") && !variant.equalsIgnoreCase("Chess")) {
                throw new IllegalArgumentException("Unsupported chess variant: " + variant);
            }
        }

        Board board = new Board();
        String initial = board.getFen();
        if (game.getFen() != null && !initial.equals(game.getFen())) {
            throw new IllegalArgumentException("Custom starting positions are not supported");
        }
        var moves = game.getHalfMoves();
        var plies = new ArrayList<ImportedGame.Ply>();
        String[] san = moves.toSanArray();
        for (var move : moves) {
            if (!board.legalMoves().contains(move) || !board.doMove(move)) {
                throw new IllegalArgumentException("Illegal move at ply " + (plies.size() + 1));
            }
            plies.add(new ImportedGame.Ply(san[plies.size()], move.toString(), board.getFen()));
        }
        return new ImportedGame(Objects.toString(game.getWhitePlayer().getName(), "?"),
                Objects.toString(game.getBlackPlayer().getName(), "?"), result, initial, plies);
    }
}
