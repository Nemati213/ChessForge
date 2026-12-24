package ru.itmo.nemat.chessforge.benchmark;

import ru.itmo.nemat.chessforge.benchmark.BenchmarkResult.Mode;

import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Formatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

record BenchmarkSeries(List<Configuration> configurations, int warmups, int repetitions) {
    record Configuration(Mode mode, int workers) {
        Configuration {
            Objects.requireNonNull(mode);
            if (workers < 1 || (mode == Mode.SEQUENTIAL && workers != 1)) {
                throw new IllegalArgumentException("Expected positive workers (one in sequential mode)");
            }
        }
    }

    @FunctionalInterface
    interface Trial {
        BenchmarkResult run(Configuration configuration) throws IOException, InterruptedException;
    }

    BenchmarkSeries {
        configurations = List.copyOf(configurations);
        if (configurations.isEmpty() || configurations.stream().distinct().count() != configurations.size()) {
            throw new IllegalArgumentException("Expected distinct benchmark configurations");
        }
        if (warmups < 0 || repetitions < 1) {
            throw new IllegalArgumentException("Expected non-negative warmups and positive repetitions");
        }
    }

    static BenchmarkSeries parse(String mode, String workers, int warmups, int repetitions) {
        if (!mode.equalsIgnoreCase("compare")) {
            var config = new Configuration(Mode.valueOf(mode.toUpperCase(Locale.ROOT)), Integer.parseInt(workers));
            return new BenchmarkSeries(List.of(config), warmups, repetitions);
        }
        var configurations = new ArrayList<Configuration>();
        configurations.add(new Configuration(Mode.SEQUENTIAL, 1));
        for (String count : workers.split(",", -1)) {
            configurations.add(new Configuration(Mode.PARALLEL, Integer.parseInt(count)));
        }
        return new BenchmarkSeries(configurations, warmups, repetitions);
    }

    List<BenchmarkResult> run(Trial trial, Writer csv, String pgn) throws IOException, InterruptedException {
        var results = new ArrayList<BenchmarkResult>();
        var order = new ArrayList<>(configurations);
        csv.write("pgn,warmups,round,mode,workers,threads,hashMb,depth,positions,elapsedNanos,positionsPerSecond\n");
        for (int round = -warmups; round < repetitions; round++) {
            for (var configuration : order) {
                var result = trial.run(configuration);
                if (round < 0) continue;
                results.add(result);
                csv.write(String.format(Locale.ROOT, "\"%s\",%d,%d,%s,%d,%d,%d,%d,%d,%d,%.6f%n",
                        pgn.replace("\"", "\"\""), warmups, round + 1, result.mode(), result.workers(),
                        result.threads(), result.hashMb(), result.depth(), result.positions(),
                        result.elapsedNanos(), result.positionsPerSecond()));
                csv.flush();
            }
            Collections.rotate(order, -1);
        }
        return results;
    }

    String summary(List<BenchmarkResult> results) {
        var first = results.get(0);
        var output = new Formatter(Locale.ROOT);
        output.format("depth=%d positions=%d threads=%d hashMb=%d warmups=%d repetitions=%d%n",
                first.depth(), first.positions(), first.threads(), first.hashMb(), warmups, repetitions);
        double baseline = 0;
        for (var config : configurations) {
            double[] times = results.stream()
                    .filter(r -> r.mode() == config.mode() && r.workers() == config.workers())
                    .mapToDouble(BenchmarkResult::elapsedSeconds).sorted().toArray();
            double median = medianOfSorted(times);
            if (config.mode() == Mode.SEQUENTIAL) baseline = median;
            output.format(
                    "mode=%s workers=%d medianSeconds=%.6f min=%.6f max=%.6f positionsPerSecond=%.3f",
                    config.mode(), config.workers(), median, times[0], times[times.length - 1],
                    first.positions() / median);
            if (baseline > 0) {
                double speedup = baseline / median;
                output.format(" speedup=%.3fx efficiency=%.1f%%",
                        speedup, 100 * speedup / config.workers());
            }
            output.format("%n");
        }
        return output.toString();
    }

    private static double medianOfSorted(double[] times) {
        int mid = times.length / 2;
        return times.length % 2 == 1 ? times[mid] : (times[mid - 1] + times[mid]) / 2;
    }
}
