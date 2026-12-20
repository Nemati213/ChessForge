package ru.itmo.nemat.chessforge.engine;

public record Evaluation(Type type, int value) {
    public enum Type { CP, MATE }
}
