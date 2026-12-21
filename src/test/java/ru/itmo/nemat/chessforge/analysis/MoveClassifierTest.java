package ru.itmo.nemat.chessforge.analysis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.itmo.nemat.chessforge.engine.Evaluation;
import ru.itmo.nemat.chessforge.game.ImportedGame;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static ru.itmo.nemat.chessforge.analysis.MoveClassification.*;
import static ru.itmo.nemat.chessforge.engine.Evaluation.Type.*;

class MoveClassifierTest {
    private MoveAnalysis move(int ply, Evaluation before, Evaluation after) {
        var played = ply == 1 ? new ImportedGame.Ply("d4", "d2d4", "")
                : new ImportedGame.Ply("d5", "d7d5", "");
        return new MoveAnalysis(ply, played, Optional.empty(), Optional.of(before), Optional.of(after), List.of());
    }

    @ParameterizedTest
    @CsvSource({"-10,EXCELLENT", "0,EXCELLENT", "20,EXCELLENT", "21,GOOD", "50,GOOD",
            "51,INACCURACY", "100,INACCURACY", "101,MISTAKE", "200,MISTAKE", "201,BLUNDER"})
    void sameThresholdsForEachColor(int loss, MoveClassification expected) {
        var start = new Evaluation(CP, 100);
        for (var move : List.of(move(1, start, new Evaluation(CP, 100 - loss)),
                move(2, start, new Evaluation(CP, 100 + loss)))) {
            assertEquals(Math.max(0, loss), move.centipawnLoss().orElseThrow());
            assertEquals(expected, move.classification());
        }
    }

    @Test
    void bestMoveTakesPrecedenceOverSearchFluctuations() {
        var played = new ImportedGame.Ply("d4", "d2d4", "");
        var move = new MoveAnalysis(1, played, Optional.of("d2d4"), Optional.of(new Evaluation(CP, 100)),
                Optional.of(new Evaluation(CP, 60)), List.of());
        assertEquals(40, move.centipawnLoss().orElseThrow());
        assertEquals(BEST, move.classification());
    }

    @Test
    void mateForEitherSideIsNeverConvertedToCentipawns() {
        var cp = new Evaluation(CP, 25);
        var whiteMate = new Evaluation(MATE, 3);
        var blackMate = new Evaluation(MATE, -2);
        assertEquals(BLUNDER, move(2, cp, whiteMate).classification());
        assertEquals(EXCELLENT, move(2, cp, blackMate).classification());
        assertEquals(EXCELLENT, move(1, cp, whiteMate).classification());
        assertEquals(UNCLASSIFIED, move(1, blackMate, blackMate).classification());
        assertEquals(UNCLASSIFIED, move(1, whiteMate, cp).classification());
        assertTrue(move(1, whiteMate, cp).centipawnLoss().isEmpty());
        assertTrue(move(2, blackMate, whiteMate).centipawnLoss().isEmpty());
    }
}
