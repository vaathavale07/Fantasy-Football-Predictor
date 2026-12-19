package com.vaathavale07.evaluation;

public record EvaluationResult(
        double mae,
        double rmse,
        int gamesEvaluated,
        int gamesSkipped
) {}