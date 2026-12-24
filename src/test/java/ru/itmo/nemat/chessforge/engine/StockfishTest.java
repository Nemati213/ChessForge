package ru.itmo.nemat.chessforge.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ru.itmo.nemat.chessforge.analysis.GameAnalysis;
import ru.itmo.nemat.chessforge.analysis.MoveClassification;
import ru.itmo.nemat.chessforge.analysis.ParallelGameAnalyzer;
import ru.itmo.nemat.chessforge.analysis.SequentialGameAnalyzer;
import ru.itmo.nemat.chessforge.execution.EngineWorkerPool;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.nio.file.Files;
import java.nio.file.Path;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "STOCKFISH_PATH", matches = ".+")
class StockfishTest {
    private final UciEngineFactory factory = new UciEngineFactory(Path.of(System.getenv("STOCKFISH_PATH")),
            new UciEngineOptions(1, 16));

    @Test
    void analyzesWithConfiguredResources() throws Exception {
        var configuredFactory = new UciEngineFactory(factory.executable(), new UciEngineOptions(2, 64));
        var game = new PgnImporter().parse(Files.readString(Path.of("examples/fools-mate.pgn")));
        try (var engine = configuredFactory.create()) {
            var mate = engine.analyze(game.movesThrough(3), 8);
            assertThat(mate.bestMove()).contains("d8h4");
            assertThat(mate.line().orElseThrow().score()).isEqualTo(new Evaluation(Evaluation.Type.MATE, 1));
        }
    }

    @Test
    void analyzesAnotherPositionAfterReset() throws Exception {
        var game = new PgnImporter().parse(Files.readString(Path.of("examples/fools-mate.pgn")));
        try (var engine = UciEngine.start(factory.executable(), factory.options())) {
            assertThat(engine.analyze(game.movesThrough(3), 8).bestMove()).contains("d8h4");

            engine.reset();

            var initial = engine.analyze(game.movesThrough(0), 8);
            assertThat(initial.bestMove()).isPresent();
            assertThat(initial.line().orElseThrow().score().type()).isEqualTo(Evaluation.Type.CP);
        }
    }

    @Test
    void fullReportFindsFoolsMate() throws Exception {
        var game = new PgnImporter().parse(Files.readString(Path.of("examples/fools-mate.pgn")));
        try (ChessEngine engine = factory.create()) {
            assertFoolsMate(new SequentialGameAnalyzer(engine).analyze(game, 10));
        }
    }

    @Test
    @Timeout(30)
    void parallelReportFindsFoolsMate() throws Exception {
        var game = new PgnImporter().parse(Files.readString(Path.of("examples/fools-mate.pgn")));
        try (var pool = EngineWorkerPool.start(2, 1, factory)) {
            assertFoolsMate(new ParallelGameAnalyzer(pool).analyze(game, 10));
        }
    }

    private static void assertFoolsMate(GameAnalysis report) {
        assertThat(report.moves()).hasSize(4);
        var blunder = report.moves().get(2);
        var mate = report.moves().get(3);
        assertThat(blunder.classification()).isEqualTo(MoveClassification.BLUNDER);
        assertThat(blunder.after()).contains(new Evaluation(Evaluation.Type.MATE, -1));
        assertThat(mate.classification()).isEqualTo(MoveClassification.BEST);
        assertThat(mate.bestMove()).contains("d8h4");
        assertThat(mate.variation()).startsWith("d8h4");
        assertThat(mate.centipawnLoss()).isEmpty();
    }

    @Test
    void analyzesThreePositionsOfTheSameGame() throws Exception {
        var game = new PgnImporter().parse(Files.readString(Path.of("examples/fools-mate.pgn")));
        try (ChessEngine engine = factory.create()) {
            var ordinary = engine.analyze(game.movesThrough(2), 8);
            assertThat(ordinary.bestMove()).isPresent();
            assertThat(ordinary.line().orElseThrow().score().type()).isEqualTo(Evaluation.Type.CP);

            var mate = engine.analyze(game.movesThrough(3), 8);
            assertThat(mate.bestMove()).contains("d8h4");
            assertThat(mate.line().orElseThrow().score()).isEqualTo(new Evaluation(Evaluation.Type.MATE, 1));

            var end = engine.analyze(game.movesThrough(4), 8);
            assertThat(end.bestMove()).isEmpty();
        }
    }

    @Test
    @Timeout(15)
    void searchesWithTwoStockfishProcesses() throws Exception {
        var game = new PgnImporter().parse(Files.readString(Path.of("examples/fools-mate.pgn")));
        try (var pool = EngineWorkerPool.start(2, 2, factory)) {
            var normal = pool.submit(2, game.movesThrough(2), 8);
            var mate = pool.submit(3, game.movesThrough(3), 8);
            assertThat(normal.get(5, SECONDS).line().orElseThrow().score().type()).isEqualTo(Evaluation.Type.CP);
            assertThat(mate.get(5, SECONDS).bestMove()).contains("d8h4");
        }
    }
}
