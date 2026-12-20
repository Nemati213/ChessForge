package ru.itmo.nemat.chessforge.engine;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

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
        assertEquals("e2e3", result.bestMove().orElseThrow());
        var line = result.line().orElseThrow();
        assertEquals(12, line.depth());
        assertEquals(new Evaluation(Evaluation.Type.CP, -75), line.score());
        assertEquals(743, line.timeMillis().orElseThrow());
        assertEquals(List.of("e2e3", "d7d5"), line.variation());
    }

    @Test
    void acceptsSignedMateAndPromotion() throws IOException {
        parser.info("info depth 9 score mate -2 pv a7a8n");
        var result = parser.finish("bestmove a7a8n");
        assertEquals(new Evaluation(Evaluation.Type.MATE, -2), result.line().orElseThrow().score());
        assertEquals("a7a8n", result.bestMove().orElseThrow());
    }

    @Test
    void noInventedMoveOrScoreForTerminalPosition() throws IOException {
        assertTrue(parser.finish("bestmove (none)").bestMove().isEmpty());
        assertTrue(parser.finish("bestmove 0000").line().isEmpty());
        parser.info("info depth 0 score mate 0");
        assertEquals(0, parser.finish("bestmove (none)").line().orElseThrow().score().value());
    }

    @Test
    void rejectsBrokenRecords() {
        assertThrows(IOException.class, () -> parser.info("info depth 2 score cp"));
        assertThrows(IOException.class, () -> parser.info("info depth x score mate 1"));
        assertThrows(IOException.class, () -> parser.finish("bestmove bogus"));
    }
}
