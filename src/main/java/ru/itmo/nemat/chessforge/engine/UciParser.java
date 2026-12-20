package ru.itmo.nemat.chessforge.engine;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Pattern;

final class UciParser {
    static final Pattern MOVE = Pattern.compile("[a-h][1-8][a-h][1-8][qrbn]?");
    private EngineAnalysis.Line latest;

    void info(String line) throws IOException {
        List<String> fields = Arrays.asList(line.split("\\s+"));
        if (!fields.get(0).equals("info") || fields.contains("string")
                || fields.contains("lowerbound") || fields.contains("upperbound")
                || !fields.contains("score") || !fields.contains("depth")) {
            return;
        }
        try {
            if (fields.contains("multipv") && integer(fields, "multipv") != 1) {
                return;
            }
            int score = fields.indexOf("score");
            Evaluation.Type type = switch (fields.get(score + 1)) {
                case "cp" -> Evaluation.Type.CP;
                case "mate" -> Evaluation.Type.MATE;
                default -> throw new IOException("Unknown UCI score: " + line);
            };
            var evaluation = new Evaluation(type, Integer.parseInt(fields.get(score + 2)));
            var time = fields.contains("time")
                    ? OptionalLong.of(Long.parseLong(fields.get(fields.indexOf("time") + 1)))
                    : OptionalLong.empty();
            int pv = fields.indexOf("pv");
            List<String> moves = pv < 0 ? List.of() : fields.stream().skip(pv + 1L)
                    .takeWhile(move -> MOVE.matcher(move).matches()).toList();
            latest = new EngineAnalysis.Line(integer(fields, "depth"), evaluation, moves, time);
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            throw new IOException("Malformed UCI info: " + line, e);
        }
    }

    private static int integer(List<String> fields, String key) {
        return Integer.parseInt(fields.get(fields.indexOf(key) + 1));
    }

    EngineAnalysis finish(String line) throws IOException {
        String[] parts = line.split("\\s+");
        if (parts.length < 2 || !parts[0].equals("bestmove")) {
            throw new IOException("Expected bestmove, got: " + line);
        }
        Optional<String> move = switch (parts[1]) {
            case "(none)", "0000" -> Optional.empty();
            default -> {
                if (!MOVE.matcher(parts[1]).matches()) {
                    throw new IOException("Invalid best move: " + line);
                }
                yield Optional.of(parts[1]);
            }
        };
        return new EngineAnalysis(move, Optional.ofNullable(latest));
    }
}
