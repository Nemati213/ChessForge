package ru.itmo.nemat.chessforge.engine;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.assertj.core.api.Assertions.*;

class UciParserTest {
    private final UciParser parser = new UciParser();

    @Test
    void keepsLatestExactPrimaryScoreAndIgnoresPonder() throws IOException {
        parser.info("info depth 1 score cp 10");
        parser.info("info   depth 12 multipv 1 score cp -75 nodes 39614 time 743 pv e2e3 d7d5");
        parser.info("info depth 12 multipv 2 score cp -140 pv d2d3");
        parser.info("info depth 13 score cp 15 lowerbound");
        parser.info("info depth 13 currmove c2c4");
        parser.info("info string depth 42 score mate 9");
        var result = parser.finish("bestmove e2e3 ponder d7d5");
        assertThat(result.bestMove()).contains("e2e3");
        var line = result.line().orElseThrow();
        assertThat(line.depth()).isEqualTo(12);
        assertThat(line.score()).isEqualTo(new Evaluation(Evaluation.Type.CP, -75));
        assertThat(line.timeMillis()).hasValue(743);
        assertThat(line.variation()).containsExactly("e2e3", "d7d5");
    }

    @Test
    void acceptsSignedMateAndPromotion() throws IOException {
        parser.info("info depth 9 score mate -2 pv a7a8n");
        var result = parser.finish("bestmove a7a8n");
        assertThat(result.line().orElseThrow().score()).isEqualTo(new Evaluation(Evaluation.Type.MATE, -2));
        assertThat(result.bestMove()).contains("a7a8n");
    }

    @Test
    void noInventedMoveOrScoreForTerminalPosition() throws IOException {
        assertThat(parser.finish("bestmove (none)").bestMove()).isEmpty();
        assertThat(parser.finish("bestmove 0000").line()).isEmpty();
        parser.info("info depth 0 score mate 0");
        assertThat(parser.finish("bestmove (none)").line().orElseThrow().score().value()).isEqualTo(0);
    }

    @Test
    void rejectsBrokenRecords() {
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> parser.info("info depth 2 score cp"));
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> parser.info("info depth x score mate 1"));
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> parser.finish("bestmove bogus"));
    }
}
