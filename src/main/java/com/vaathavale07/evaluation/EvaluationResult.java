package com.vaathavale07.evaluation;

import java.util.List;

public record EvaluationResult(
        double mae,
        double rmse,
        int gamesEvaluated,
        int gamesSkipped,
        List<TierResult> tiers
) {
    public EvaluationResult {
        tiers = List.copyOf(tiers);
    }

    public record TierResult(
            String projectedPprRange,
            double mae,
            int gamesEvaluated
    ) {}
}