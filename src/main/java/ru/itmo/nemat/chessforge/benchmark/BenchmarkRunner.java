package ru.itmo.nemat.chessforge.benchmark;

import ru.itmo.nemat.chessforge.analysis.GameAnalyzer;
import ru.itmo.nemat.chessforge.analysis.ParallelGameAnalyzer;
import ru.itmo.nemat.chessforge.analysis.SequentialGameAnalyzer;
import ru.itmo.nemat.chessforge.benchmark.BenchmarkResult.Mode;
import ru.itmo.nemat.chessforge.engine.UciEngineFactory;
import ru.itmo.nemat.chessforge.engine.UciEngineOptions;
import ru.itmo.nemat.chessforge.execution.EngineWorkerPool;
import ru.itmo.nemat.chessforge.game.ImportedGame;
import ru.itmo.nemat.chessforge.game.PgnImporter;

import java.io.IOException;
import java.io.Writer;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;

public final class BenchmarkRunner {
    public BenchmarkResult measure(GameAnalyzer analyzer, ImportedGame game, int depth,
                                   Mode mode, int workers, UciEngineOptions options)
            throws IOException, InterruptedException {
        var config = new BenchmarkSeries.Configuration(mode, workers);
        if (depth < 1) throw new IllegalArgumentException("Expected positive depth");
        Objects.requireNonNull(options);
        Objects.requireNonNull(analyzer);
        Objects.requireNonNull(game);

        long start = System.nanoTime();
        var report = analyzer.analyze(game, depth);
        long elapsed = System.nanoTime() - start;

        return new BenchmarkResult(config.mode(), config.workers(), options.threads(), options.hashMb(),
                depth, report.moves().size() + 1, elapsed);
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        if (args.length > 9) {
            throw new IllegalArgumentException("Expected: [file.pgn] [sequential|parallel|compare] [depth] "
                    + "[workers] [threads] [hashMb] [warmups] [repetitions] [csv]");
        }
        Path pgn = Path.of(args.length > 0 ? args[0] : "examples/fools-mate.pgn");
        String mode = args.length > 1 ? args[1] : "sequential";
        int depth = args.length > 2 ? Integer.parseInt(args[2]) : 12;
        if (depth < 1) throw new IllegalArgumentException("Expected positive depth");
        int availableProcessors = Runtime.getRuntime().availableProcessors();
        String workers = args.length > 3 ? args[3]
                : mode.equalsIgnoreCase("sequential") ? "1" : Integer.toString(Math.min(2, availableProcessors));
        int threads = args.length > 4 ? Integer.parseInt(args[4]) : 1;
        int hashMb = args.length > 5 ? Integer.parseInt(args[5]) : 64;
        var options = new UciEngineOptions(threads, hashMb);
        int warmups = args.length > 6 ? Integer.parseInt(args[6]) : 1;
        int repetitions = args.length > 7 ? Integer.parseInt(args[7]) : 5;
        var series = BenchmarkSeries.parse(mode, workers, warmups, repetitions);
        for (var config : series.configurations()) {
            validateResourceBudget(config.workers(), options, availableProcessors);
        }

        var game = new PgnImporter().parse(Files.readString(pgn));
        String executable = System.getenv("STOCKFISH_PATH");
        var factory = new UciEngineFactory(
                Path.of(executable == null || executable.isBlank() ? "stockfish" : executable), options);

        var runner = new BenchmarkRunner();
        System.out.println("PGN: " + pgn);
        try (var csv = args.length > 8 ? openCsv(Path.of(args[8])) : Writer.nullWriter()) {
            var results = series.run(config -> runner.runOnce(config, factory, game, depth), csv, pgn.toString());
            System.out.print(series.summary(results));
        }
    }

    private static Writer openCsv(Path path) throws IOException {
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        return Files.newBufferedWriter(path, StandardOpenOption.CREATE_NEW);
    }

    private BenchmarkResult runOnce(BenchmarkSeries.Configuration config, UciEngineFactory factory,
                                    ImportedGame game, int depth) throws IOException, InterruptedException {
        if (config.mode() == Mode.SEQUENTIAL) {
            try (var engine = factory.create()) {
                return measure(new SequentialGameAnalyzer(engine), game, depth, config.mode(), 1, factory.options());
            }
        }
        try (var pool = EngineWorkerPool.start(config.workers(), config.workers(), factory)) {
            return measure(new ParallelGameAnalyzer(pool), game, depth, config.mode(), config.workers(), factory.options());
        }
    }

    private static void validateResourceBudget(int workers, UciEngineOptions options, int availableProcessors) {
        long totalThreads = (long) workers * options.threads();
        if (totalThreads > availableProcessors) {
            throw new IllegalArgumentException("Requested " + totalThreads
                    + " search threads, available processors: " + availableProcessors);
        }
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
            long freeBytes = os.getFreeMemorySize();
            if (freeBytes > 0 && (long) workers * options.hashMb() > freeBytes / (1024 * 1024)) {
                throw new IllegalArgumentException("Requested total Hash exceeds available memory");
            }
        }
    }
}
