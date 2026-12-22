package ru.itmo.nemat.chessforge.game;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.*;

class PgnImporterTest {
    private final PgnImporter importer = new PgnImporter();

    @Test
    void importsMainLineAndPreservesHistory() {
        var game = importer.parse("""
                [White "Ada"]
                [Black "Linus"]
                [Result "0-1"]

                1. f3 {[%clk 0:09:57]} (1. e4 e5) e5
                2. g4 $2 Qh4# 0-1
                """);
        assertThat(game.white()).isEqualTo("Ada");
        assertThat(game.black()).isEqualTo("Linus");
        assertThat(game.result()).isEqualTo("0-1");
        assertThat(game.movesThrough(0)).isEmpty();
        assertThat(game.movesThrough(3)).containsExactly("f2f3", "e7e5", "g2g4");
        assertThat(game.plies().get(3).san()).isEqualTo("Qh4#");
        assertThat(game.fenAt(0)).isEqualTo("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1");
        assertThat(game.fenAt(4)).isEqualTo("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3");
    }

    @Test
    void handlesCastlingEnPassantAndPromotion() {
        var game = importer.parse("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. O-O 1/2-1/2");
        assertThat(game.plies().get(8).uci()).isEqualTo("e1g1");
        assertThat(game.sanAt(8, "e1g1")).isEqualTo("O-O");
        var ep = importer.parse("1. e4 a6 2. e5 d5 3. exd6 1-0");
        assertThat(ep.plies().get(4).uci()).isEqualTo("e5d6");
        assertThat(ep.sanAt(4, "e5d6")).isEqualTo("exd6");
        var promotion = importer.parse("1. a4 h5 2. a5 h4 3. a6 h3 4. axb7 hxg2 5. bxa8=Q 1-0");
        assertThat(promotion.plies().get(8).uci()).isEqualTo("b7a8q");
        assertThat(promotion.sanAt(8, "b7a8q")).isEqualTo("bxa8=Q");
        assertThat(promotion.sanAt(9, "g2h1q")).isEqualTo("gxh1=Q");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "1. e4 e5 *", "1. e4 e5", "1-0", "1. e5 1-0", "1. e4 e5 2. Qxe8 1-0",
            "[Result \"0-1\"]\n\n1. e4 1-0", "1. e4 1-0\n\n1. f3 0-1",
            "[Variant \"Chess960\"]\n\n1. e4 1-0",
            "[FEN \"8/8/8/8/8/8/K7/7k w - - 0 1\"]\n\n1. Ka3 1/2-1/2"})
    void rejectsUnsupportedGames(String pgn) {
        assertThatIllegalArgumentException().isThrownBy(() -> importer.parse(pgn));
    }
}
