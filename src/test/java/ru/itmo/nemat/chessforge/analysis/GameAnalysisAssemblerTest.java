package ru.itmo.nemat.chessforge.analysis;

import org.junit.jupiter.api.Test;
import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class GameAnalysisAssemblerTest {
    @Test
    void rejectsMissingOrExtraPositions() {
        var game = new PgnImporter().parse("1. e4 1-0");
        var empty = new EngineAnalysis(Optional.empty(), Optional.empty());

        assertThatIllegalArgumentException().isThrownBy(() ->
                GameAnalysisAssembler.assemble(game, 10, List.of(empty)));
        assertThatIllegalArgumentException().isThrownBy(() ->
                GameAnalysisAssembler.assemble(game, 10, List.of(empty, empty, empty)));
    }
}
