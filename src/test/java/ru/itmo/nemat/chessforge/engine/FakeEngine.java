package ru.itmo.nemat.chessforge.engine;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public class FakeEngine {
    public static void main(String[] args) throws Exception {
        var input = new BufferedReader(new InputStreamReader(System.in));
        var pid = Path.of(args[1]);
        var log = pid.resolveSibling("commands");
        Files.writeString(pid, Long.toString(ProcessHandle.current().pid()));
        String best = "e2e4";
        int readinessRequests = 0;
        String command;
        while ((command = input.readLine()) != null) {
            Files.writeString(log, command + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            switch (command) {
                case "uci" -> {
                    if (args[0].equals("exit")) return;
                    System.out.println("id name FakeEngine");
                    if (!args[0].equals("plain")) {
                        System.out.println("option name Threads type spin default 1 min 1 max 8");
                        if (!args[0].equals("missing-hash")) {
                            System.out.println("option name Hash type spin default 16 min 1 max 256");
                        }
                    }
                    System.out.println("uciok");
                }
                case "ucinewgame" -> {}
                case "isready" -> {
                    readinessRequests++;
                    if (args[0].equals("hang-ready") || (args[0].equals("hang-reset") && readinessRequests > 1)) {
                        Thread.sleep(60_000);
                    }
                    System.out.println("info string preparing");
                    System.out.println("readyok");
                }
                case "position startpos" -> best = "e2e4";
                case "position startpos moves e2e4" -> best = "e7e5";
                case "go depth 8" -> {
                    if (args[0].equals("hang")) Thread.sleep(60_000);
                    System.out.println("info depth 8 score cp 17 pv " + best);
                    System.out.println("bestmove " + best);
                }
                case "quit" -> { return; }
                default -> {
                    if (args[0].equals("plain") || !command.matches("setoption name (Threads|Hash) value \\d+")) {
                        throw new IllegalArgumentException(command);
                    }
                }
            }
        }
    }
}
