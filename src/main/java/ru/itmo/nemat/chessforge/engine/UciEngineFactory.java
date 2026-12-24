package ru.itmo.nemat.chessforge.engine;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;

public record UciEngineFactory(Path executable, UciEngineOptions options) implements EngineFactory {
    public UciEngineFactory {
        Objects.requireNonNull(executable);
        Objects.requireNonNull(options);
    }

    @Override
    public ChessEngine create() throws IOException, InterruptedException {
        return UciEngine.start(executable, options);
    }
}
