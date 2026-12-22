package ru.itmo.nemat.chessforge.engine;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;

public record UciEngineFactory(Path executable) implements EngineFactory {
    public UciEngineFactory {
        Objects.requireNonNull(executable);
    }

    @Override
    public ChessEngine create() throws IOException, InterruptedException {
        return UciEngine.start(executable);
    }
}
