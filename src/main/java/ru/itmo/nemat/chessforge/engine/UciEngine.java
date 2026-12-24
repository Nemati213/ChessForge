package ru.itmo.nemat.chessforge.engine;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

public final class UciEngine implements ChessEngine {
    private static final Pattern RESOURCE_OPTION = Pattern.compile(
            "option\\s+name\\s+(Threads|Hash)\\s+type\\s+spin\\s+default\\s+-?\\d+\\s+min\\s+(-?\\d+)\\s+max\\s+(-?\\d+)");

    private record SpinRange(long min, long max) {}

    private final Process process;
    private final BufferedWriter writer;
    private final BufferedReader reader;
    private final long timeoutMillis;
    private final ExecutorService io = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "uci-io");
        thread.setDaemon(true);
        return thread;
    });

    public static UciEngine start(Path executable) throws IOException, InterruptedException {
        return start(List.of(executable.toString()), Duration.ofSeconds(30));
    }

    public static UciEngine start(Path executable, UciEngineOptions options) throws IOException, InterruptedException {
        return start(List.of(executable.toString()), Duration.ofSeconds(30), options);
    }

    static UciEngine start(List<String> command, Duration timeout) throws IOException, InterruptedException {
        return start(command, timeout, Optional.empty());
    }

    static UciEngine start(List<String> command, Duration timeout, UciEngineOptions options)
            throws IOException, InterruptedException {
        return start(command, timeout, Optional.of(options));
    }

    private static UciEngine start(List<String> command, Duration timeout, Optional<UciEngineOptions> options)
            throws IOException, InterruptedException {
        var engine = new UciEngine(command, timeout);
        engine.exchange(() -> {
            engine.send("uci");
            if (options.isPresent()) {
                engine.configure(options.get());
            } else {
                engine.await("uciok");
            }
            engine.send("ucinewgame");
            engine.send("isready");
            engine.await("readyok");
            return null;
        });
        return engine;
    }

    private void configure(UciEngineOptions options) throws IOException {
        Map<String, SpinRange> ranges = new HashMap<>();
        String line;
        while (!(line = read("uciok")).equals("uciok")) {
            var matcher = RESOURCE_OPTION.matcher(line);
            if (matcher.matches()) {
                ranges.put(matcher.group(1), new SpinRange(
                        Long.parseLong(matcher.group(2)), Long.parseLong(matcher.group(3))));
            }
        }
        validateOption(ranges, "Threads", options.threads());
        validateOption(ranges, "Hash", options.hashMb());
        send("setoption name Threads value " + options.threads());
        send("setoption name Hash value " + options.hashMb());
    }

    private static void validateOption(Map<String, SpinRange> ranges, String name, int value) throws IOException {
        var range = ranges.get(name);
        if (range == null) {
            throw new IOException("Engine does not advertise spin option " + name);
        }
        if (value < range.min() || value > range.max()) {
            throw new IOException("Engine option " + name + " requires a value in "
                    + range.min() + ".." + range.max() + ", got " + value);
        }
    }

    private UciEngine(List<String> command, Duration timeout) throws IOException {
        timeoutMillis = timeout.toMillis();
        if (timeoutMillis < 1) {
            throw new IllegalArgumentException("Expected a positive timeout");
        }
        process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        writer = process.outputWriter(StandardCharsets.UTF_8);
        reader = process.inputReader(StandardCharsets.UTF_8);
    }

    @Override
    public synchronized EngineAnalysis analyze(List<String> moves, int depth)
            throws IOException, InterruptedException {
        List<String> history = List.copyOf(moves);
        if (depth < 1 || history.stream().anyMatch(move -> !UciParser.MOVE.matcher(move).matches())) {
            throw new IllegalArgumentException("Expected a positive depth and coordinate moves");
        }
        return exchange(() -> {
            send("position startpos" + (history.isEmpty() ? "" : " moves " + String.join(" ", history)));
            send("go depth " + depth);
            var parser = new UciParser();
            while (true) {
                String line = read("bestmove");
                if (line.startsWith("bestmove")) {
                    return parser.finish(line);
                }
                parser.info(line);
            }
        });
    }

    private void send(String command) throws IOException {
        writer.write(command);
        writer.newLine();
        writer.flush();
    }

    private String read(String expected) throws IOException {
        String line = reader.readLine();
        if (line == null) {
            throw new EOFException("UCI stream ended before " + expected);
        }
        return line.strip();
    }

    private void await(String marker) throws IOException {
        while (!read(marker).equals(marker)) {
        }
    }

    private <T> T exchange(Callable<T> action) throws IOException, InterruptedException {
        if (io.isShutdown()) {
            throw new IllegalStateException("UCI session closed");
        }
        try {
            return io.submit(action).get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            abort();
            throw new IOException("UCI timeout after " + timeoutMillis + " ms", e);
        } catch (InterruptedException e) {
            abort();
            throw e;
        } catch (ExecutionException e) {
            abort();
            if (e.getCause() instanceof IOException failure) {
                throw failure;
            }
            throw new IOException("UCI exchange failed", e.getCause());
        }
    }

    private void abort() {
        io.shutdownNow();
        process.destroyForcibly();
        try {
            process.waitFor(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public synchronized void close() {
        if (io.isShutdown()) {
            return;
        }
        io.shutdown();
        try (reader; writer) {
            send("quit");
            if (!process.waitFor(2, TimeUnit.SECONDS)) {
                abort();
            }
        } catch (IOException e) {
            abort();
        } catch (InterruptedException e) {
            abort();
            Thread.currentThread().interrupt();
        }
    }

    public synchronized void reset()
            throws IOException, InterruptedException {
        exchange(() -> {
            send("ucinewgame");
            send("isready");
            await("readyok");
            return null;
        });
    }
}
