package ru.itmo.nemat.chessforge.engine;

import java.io.IOException;

@FunctionalInterface
public interface EngineFactory {
    ChessEngine create() throws IOException, InterruptedException;
}
