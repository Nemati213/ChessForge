package ru.itmo.nemat.chessforge.analysis;

import ru.itmo.nemat.chessforge.engine.EngineAnalysis;
import ru.itmo.nemat.chessforge.execution.EngineWorkerPool;
import ru.itmo.nemat.chessforge.game.ImportedGame;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;

public final class ParallelGameAnalyzer implements GameAnalyzer {
    private final EngineWorkerPool pool;

    public ParallelGameAnalyzer(EngineWorkerPool pool) {
        this.pool = pool;
    }

    @Override
    public GameAnalysis analyze(ImportedGame game, int depth) throws IOException, InterruptedException {
        if (depth < 1) {
            throw new IllegalArgumentException("Expected a positive depth");
        }
        var history = game.movesThrough(game.plies().size());
        int count = history.size() + 1;
        var positions = new ArrayList<EngineAnalysis>(Collections.nCopies(count, null));
        var pending = new HashMap<Integer, CompletableFuture<EngineAnalysis>>();
        var completed = new LinkedBlockingQueue<Integer>();
        int next = 0;
        try {
            while (next < count || !pending.isEmpty()) {
                while (next < count && pending.size() < pool.parallelism()) {
                    int ply = next++;
                    var future = pool.submit(ply, history.subList(0, ply), depth);
                    pending.put(ply, future);
                    future.whenComplete((result, error) -> completed.add(ply));
                }
                int ply = completed.take();
                positions.set(ply, pending.remove(ply).get());
            }
        } catch (ExecutionException e) {
            var cause = e.getCause();
            if (cause instanceof IOException failure) throw failure;
            if (cause instanceof InterruptedException interrupted) throw interrupted;
            if (cause instanceof RuntimeException failure) throw failure;
            throw new IOException("Position analysis failed", cause);
        } finally {
            pending.values().forEach(future -> future.cancel(false));
        }
        return GameAnalysisAssembler.assemble(game, depth, positions);
    }
}
