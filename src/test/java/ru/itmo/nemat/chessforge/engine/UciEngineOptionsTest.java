package ru.itmo.nemat.chessforge.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.*;

class UciEngineOptionsTest {
    @Test
    void retainsResourceSettings() {
        var options = new UciEngineOptions(2, 64);
        assertThat(options.threads()).isEqualTo(2);
        assertThat(options.hashMb()).isEqualTo(64);
    }

    @ParameterizedTest
    @CsvSource({"0, 64", "-1, 64", "2, 0", "2, -1"})
    void rejectsNonPositiveSettings(int threads, int hashMb) {
        assertThatIllegalArgumentException().isThrownBy(() -> new UciEngineOptions(threads, hashMb));
    }
}
