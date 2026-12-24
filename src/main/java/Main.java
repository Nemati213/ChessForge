import ru.itmo.nemat.chessforge.analysis.GameAnalysis;
import ru.itmo.nemat.chessforge.analysis.SequentialGameAnalyzer;
import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.Evaluation;
import ru.itmo.nemat.chessforge.engine.UciEngine;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

public class Main {
    public static void main(String[] args) throws IOException, InterruptedException {
        Path pgn = Path.of(args.length > 0 ? args[0] : "examples/fools-mate.pgn");
        var game = new PgnImporter().parse(Files.readString(pgn));
        boolean wholeGame = args.length < 2 || args[1].equals("all");
        int ply = wholeGame ? 0 : Integer.parseInt(args[1]);
        int depth = args.length > 2 ? Integer.parseInt(args[2]) : 12;
        if (ply < 0 || ply > game.plies().size() || depth < 1 || args.length > 3) {
            throw new IllegalArgumentException("Expected: [file.pgn] [all | ply 0.." + game.plies().size()
                    + "] [positive depth]");
        }
        System.out.printf("%s - %s  %s%n", game.white(), game.black(), game.result());

        try (ChessEngine engine = UciEngine.start(enginePath())) {
            if (wholeGame) {
                System.out.printf("Analyzing %d positions at depth %d...%n", game.plies().size() + 1, depth);
                printReport(new SequentialGameAnalyzer(engine).analyze(game, depth));
                return;
            }
            System.out.printf("Ply %d/%d: %s%n", ply, game.plies().size(), game.fenAt(ply));
            var analysis = engine.analyze(game.movesThrough(ply), depth);
            analysis.line().ifPresent(line -> {
                System.out.printf("Depth %d, score (side to move): %s %d%n",
                        line.depth(), line.score().type(), line.score().value());
                if (!line.variation().isEmpty()) {
                    System.out.println("PV: " + String.join(" ", line.variation()));
                }
            });
            System.out.println("Best move: " + analysis.bestMove().orElse("(none)"));
        }
    }

    private static void printReport(GameAnalysis report) {
        System.out.println("Scores from White's perspective");
        String format = "%-14s %-9s %8s %8s %6s  %-13s %s%n";
        System.out.printf(format, "Move", "Best", "Before", "After", "CPL", "Class", "PV (UCI)");
        for (var move : report.moves()) {
            String number = (move.ply() + 1) / 2 + (move.whitePlayed() ? ". " : "... ");
            String best = move.bestMove().map(uci -> report.game().sanAt(move.ply() - 1, uci)).orElse("-");
            var loss = move.centipawnLoss();
            System.out.printf(format, number + move.played().san(), best, score(move.before()),
                    score(move.after()), loss.isPresent() ? loss.getAsInt() : "-",
                    move.classification(), String.join(" ", move.variation()));
        }
    }

    private static String score(Optional<Evaluation> score) {
        if (score.isEmpty()) return "-";
        Evaluation evaluation = score.get();
        int value = evaluation.value();
        if (evaluation.type() == Evaluation.Type.MATE) {
            if (value == 0) return "#";
            return (value > 0 ? "+M" : "-M") + Math.abs(value);
        }
        return String.format(Locale.ROOT, "%+.2f", value / 100.0);
    }

    private static Path enginePath() {
        String path = System.getenv("STOCKFISH_PATH");
        if (path != null && !path.isBlank()) {
            return Path.of(path);
        }
        Path local = Path.of("C:/Tools/stockfish/stockfish-windows-x86-64-universal.exe");
        return Files.isRegularFile(local) ? local : Path.of("stockfish");
    }
}
