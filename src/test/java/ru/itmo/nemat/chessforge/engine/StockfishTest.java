package ru.itmo.nemat.chessforge.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ru.itmo.nemat.chessforge.analysis.GameAnalyzer;
import ru.itmo.nemat.chessforge.analysis.MoveClassification;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StockfishTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "STOCKFISH_PATH", matches = ".+")
    void fullReportFindsFoolsMate() throws Exception {
        var game = new PgnImporter().parse(Files.readString(Path.of("examples/fools-mate.pgn")));
        try (ChessEngine engine = UciEngine.start(Path.of(System.getenv("STOCKFISH_PATH")))) {
            var report = new GameAnalyzer(engine).analyze(game, 10);
            assertEquals(4, report.moves().size());
            var blunder = report.moves().get(2);
            var mate = report.moves().get(3);
            assertEquals(MoveClassification.BLUNDER, blunder.classification());
            assertEquals(new Evaluation(Evaluation.Type.MATE, -1), blunder.after().orElseThrow());
            assertEquals(MoveClassification.BEST, mate.classification());
            assertEquals("d8h4", mate.bestMove().orElseThrow());
            assertEquals("d8h4", mate.variation().get(0));
            assertTrue(mate.centipawnLoss().isEmpty());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STOCKFISH_PATH", matches = ".+")
    void analyzesThreePositionsOfTheSameGame() throws Exception {
        var game = new PgnImporter().parse(Files.readString(Path.of("examples/fools-mate.pgn")));
        try (ChessEngine engine = UciEngine.start(Path.of(System.getenv("STOCKFISH_PATH")))) {
            var ordinary = engine.analyze(game.movesThrough(2), 8);
            assertTrue(ordinary.bestMove().isPresent());
            assertEquals(Evaluation.Type.CP, ordinary.line().orElseThrow().score().type());

            var mate = engine.analyze(game.movesThrough(3), 8);
            assertEquals("d8h4", mate.bestMove().orElseThrow());
            assertEquals(new Evaluation(Evaluation.Type.MATE, 1), mate.line().orElseThrow().score());

            var end = engine.analyze(game.movesThrough(4), 8);
            assertTrue(end.bestMove().isEmpty());
        }
    }
}
