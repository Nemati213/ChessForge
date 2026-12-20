import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.UciEngine;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Main {
    public static void main(String[] args) throws IOException, InterruptedException {
        Path pgn = Path.of(args.length > 0 ? args[0] : "examples/fools-mate.pgn");
        var game = new PgnImporter().parse(Files.readString(pgn));
        int ply = args.length > 1 ? Integer.parseInt(args[1]) : game.plies().size() - 1;
        int depth = args.length > 2 ? Integer.parseInt(args[2]) : 12;
        if (ply < 0 || ply > game.plies().size() || depth < 1 || args.length > 3) {
            throw new IllegalArgumentException("Expected: [file.pgn] [ply 0.." + game.plies().size()
                    + "] [positive depth]");
        }
        System.out.printf("%s - %s  %s%n", game.white(), game.black(), game.result());

        try (ChessEngine engine = UciEngine.start(enginePath())) {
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

    private static Path enginePath() {
        String path = System.getenv("STOCKFISH_PATH");
        if (path != null && !path.isBlank()) {
            return Path.of(path);
        }
        Path local = Path.of("C:/Tools/stockfish/stockfish-windows-x86-64-universal.exe");
        return Files.isRegularFile(local) ? local : Path.of("stockfish");
    }
}
