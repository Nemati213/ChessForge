package ru.itmo.nemat.chessforge.analysis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.itmo.nemat.chessforge.engine.ChessEngine;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.engine.Evaluation;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.itmo.nemat.chessforge.analysis.MoveClassification.*;
import static ru.itmo.nemat.chessforge.engine.Evaluation.Type.*;

@ExtendWith(MockitoExtension.class)
class SequentialGameAnalyzerTest {
    private static final EngineAnalysis EMPTY = new EngineAnalysis(Optional.empty(), Optional.empty());

    @Mock ChessEngine engine;

    private static EngineAnalysis response(String best, Evaluation score) {
        var line = new EngineAnalysis.Line(10, score, List.of(best), OptionalLong.empty());
        return new EngineAnalysis(Optional.of(best), Optional.of(line));
    }

    @Test
    void searchesEveryPositionOnceAndAssignsThePreMoveLine() throws Exception {
        var game = new PgnImporter().parse("1. f3 e5 2. g4 Qh4# 0-1");
        when(engine.analyze(anyList(), eq(10))).thenReturn(
                response("e2e4", new Evaluation(CP, 30)),
                response("d7d5", new Evaluation(CP, 15)),
                response("b1c3", new Evaluation(CP, 55)),
                response("d8h4", new Evaluation(MATE, 1)), EMPTY);

        var report = new SequentialGameAnalyzer(engine).analyze(game, 10);

        ArgumentCaptor<List<String>> history = ArgumentCaptor.captor();
        verify(engine, times(5)).analyze(history.capture(), eq(10));
        assertThat(history.getAllValues()).containsExactly(game.movesThrough(0), game.movesThrough(1),
                game.movesThrough(2), game.movesThrough(3), game.movesThrough(4));
        assertThat(report.moves()).hasSize(4);
        var white = report.moves().get(0);
        assertThat(white.played().san()).isEqualTo("f3");
        assertThat(white.bestMove()).contains("e2e4");
        assertThat(white.variation()).containsExactly("e2e4");
        assertThat(white.after()).contains(new Evaluation(CP, -15));
        assertThat(white.centipawnLoss()).hasValue(45);
        assertThat(white.classification()).isEqualTo(GOOD);

        var black = report.moves().get(1);
        assertThat(black.before()).isEqualTo(white.after());
        assertThat(black.centipawnLoss()).hasValue(70);
        assertThat(black.classification()).isEqualTo(INACCURACY);

        var blunder = report.moves().get(2);
        assertThat(blunder.after()).contains(new Evaluation(MATE, -1));
        assertThat(blunder.centipawnLoss()).isEmpty();
        assertThat(blunder.classification()).isEqualTo(BLUNDER);

        var mate = report.moves().get(3);
        assertThat(mate.before()).isEqualTo(blunder.after());
        assertThat(mate.after()).contains(new Evaluation(MATE, 0));
        assertThat(mate.classification()).isEqualTo(BEST);
        assertThat(mate.bestMove().map(uci -> game.sanAt(3, uci))).contains("Qh4#");
    }

    @Test
    void absenceOfScoresDoesNotTurnIntoZeroLossOrInventCheckmate() throws Exception {
        var game = new PgnImporter().parse("1. d4 d5 1/2-1/2");
        when(engine.analyze(anyList(), eq(10))).thenReturn(EMPTY, response("d7d5", new Evaluation(CP, 9)), EMPTY);

        var moves = new SequentialGameAnalyzer(engine).analyze(game, 10).moves();

        assertThat(moves.get(0).variation()).isEmpty();
        assertThat(moves.get(0).before()).isEmpty();
        assertThat(moves.get(0).centipawnLoss()).isEmpty();
        assertThat(moves.get(0).classification()).isEqualTo(UNCLASSIFIED);
        assertThat(moves.get(1).after()).isEmpty();
        assertThat(moves.get(1).classification()).isEqualTo(BEST);
    }

    @Test
    void rejectsInvalidDepthBeforeStartingSearch() {
        var game = new PgnImporter().parse("1. e4 1-0");
        assertThatIllegalArgumentException().isThrownBy(() -> new SequentialGameAnalyzer(engine).analyze(game, 0));
        verifyNoInteractions(engine);
    }

    @Test
    void propagatesEngineFailureAndStopsSearching() throws Exception {
        var game = new PgnImporter().parse("1. e4 c5 2. Nf3 1-0");
        var failure = new IOException("engine stopped");
        when(engine.analyze(anyList(), eq(10))).thenReturn(EMPTY).thenThrow(failure);

        assertThatThrownBy(() -> new SequentialGameAnalyzer(engine).analyze(game, 10)).isSameAs(failure);
        verify(engine, times(2)).analyze(anyList(), eq(10));
    }
}
