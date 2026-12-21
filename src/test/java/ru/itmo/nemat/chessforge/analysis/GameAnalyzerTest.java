package ru.itmo.nemat.chessforge.analysis;

import org.junit.jupiter.api.Test;
import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.engine.Evaluation;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;
import static ru.itmo.nemat.chessforge.analysis.MoveClassification.*;
import static ru.itmo.nemat.chessforge.engine.Evaluation.Type.*;

class GameAnalyzerTest {
    private static EngineAnalysis response(String best, Evaluation score) {
        var line = new EngineAnalysis.Line(10, score, List.of(best), OptionalLong.empty());
        return new EngineAnalysis(Optional.of(best), Optional.of(line));
    }

    private static final EngineAnalysis EMPTY = new EngineAnalysis(Optional.empty(), Optional.empty());

    private static class ScriptedEngine implements ChessEngine {
        private final List<EngineAnalysis> answers;
        private final List<List<String>> requests = new ArrayList<>();

        ScriptedEngine(EngineAnalysis... answers) {
            this.answers = List.of(answers);
        }

        @Override
        public EngineAnalysis analyze(List<String> moves, int depth) {
            assertEquals(10, depth);
            requests.add(List.copyOf(moves));
            return answers.get(requests.size() - 1);
        }

        @Override
        public void close() {}
    }

    @Test
    void searchesEveryPositionOnceAndAssignsThePreMoveLine() throws Exception {
        var game = new PgnImporter().parse("1. f3 e5 2. g4 Qh4# 0-1");
        var engine = new ScriptedEngine(
                response("e2e4", new Evaluation(CP, 30)),
                response("d7d5", new Evaluation(CP, 15)),
                response("b1c3", new Evaluation(CP, 55)),
                response("d8h4", new Evaluation(MATE, 1)), EMPTY);

        var report = new GameAnalyzer(engine).analyze(game, 10);
        assertEquals(5, engine.requests.size());
        for (int i = 0; i <= 4; i++) {
            assertEquals(game.movesThrough(i), engine.requests.get(i));
        }
        assertEquals(4, report.moves().size());
        var white = report.moves().get(0);
        assertEquals("f3", white.played().san());
        assertEquals("e2e4", white.bestMove().orElseThrow());
        assertEquals(List.of("e2e4"), white.variation());
        assertEquals(new Evaluation(CP, -15), white.after().orElseThrow());
        assertEquals(45, white.centipawnLoss().orElseThrow());
        assertEquals(GOOD, white.classification());

        var black = report.moves().get(1);
        assertEquals(white.after(), black.before());
        assertEquals(70, black.centipawnLoss().orElseThrow());
        assertEquals(INACCURACY, black.classification());

        var blunder = report.moves().get(2);
        assertEquals(new Evaluation(MATE, -1), blunder.after().orElseThrow());
        assertTrue(blunder.centipawnLoss().isEmpty());
        assertEquals(BLUNDER, blunder.classification());

        var mate = report.moves().get(3);
        assertEquals(blunder.after(), mate.before());
        assertEquals(new Evaluation(MATE, 0), mate.after().orElseThrow());
        assertEquals(BEST, mate.classification());
        assertEquals("Qh4#", game.sanAt(3, mate.bestMove().orElseThrow()));
    }

    @Test
    void absenceOfScoresDoesNotTurnIntoZeroLossOrInventCheckmate() throws Exception {
        var game = new PgnImporter().parse("1. d4 d5 1/2-1/2");
        var engine = new ScriptedEngine(EMPTY, response("d7d5", new Evaluation(CP, 9)), EMPTY);
        var moves = new GameAnalyzer(engine).analyze(game, 10).moves();
        assertTrue(moves.get(0).variation().isEmpty());
        assertTrue(moves.get(0).before().isEmpty());
        assertTrue(moves.get(0).centipawnLoss().isEmpty());
        assertEquals(UNCLASSIFIED, moves.get(0).classification());
        assertTrue(moves.get(1).after().isEmpty());
        assertEquals(BEST, moves.get(1).classification());
    }

    @Test
    void rejectsInvalidDepthBeforeStartingSearch() {
        var engine = new ScriptedEngine();
        var game = new PgnImporter().parse("1. e4 1-0");
        assertThrows(IllegalArgumentException.class, () -> new GameAnalyzer(engine).analyze(game, 0));
        assertTrue(engine.requests.isEmpty());
    }

    @Test
    void propagatesEngineFailureAndStopsSearching() {
        var game = new PgnImporter().parse("1. e4 c5 2. Nf3 1-0");
        var engine = new ChessEngine() {
            int calls;

            public EngineAnalysis analyze(List<String> moves, int depth) throws IOException {
                if (++calls == 2) throw new IOException("engine stopped");
                return EMPTY;
            }

            public void close() {}
        };
        assertThrows(IOException.class, () -> new GameAnalyzer(engine).analyze(game, 10));
        assertEquals(2, engine.calls);
    }
}
