package ru.itmo.nemat.chessforge.engine;

import java.io.IOException;
import java.util.List;

public interface ChessEngine extends AutoCloseable {
    EngineAnalysis analyze(List<String> moves, int depth) throws IOException, InterruptedException;

    @Override
    void close();
}
