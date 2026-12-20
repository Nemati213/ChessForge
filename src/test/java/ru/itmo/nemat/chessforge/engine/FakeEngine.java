package ru.itmo.nemat.chessforge.engine;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;

public class FakeEngine {
    public static void main(String[] args) throws Exception {
        var input = new BufferedReader(new InputStreamReader(System.in));
        Files.writeString(Path.of(args[1]), Long.toString(ProcessHandle.current().pid()));
        String best = "e2e4";
        String command;
        while ((command = input.readLine()) != null) {
            switch (command) {
                case "uci" -> {
                    if (args[0].equals("exit")) return;
                    System.out.println("id name FakeEngine");
                    System.out.println("uciok");
                }
                case "ucinewgame" -> {}
                case "isready" -> {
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
                default -> throw new IllegalArgumentException(command);
            }
        }
    }
}
