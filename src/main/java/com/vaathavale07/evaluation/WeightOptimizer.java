package com.vaathavale07.evaluation;

import com.vaathavale07.data.PlayerGameStats;
import com.vaathavale07.models.CombinedAverageModel;

import java.util.List;

public class WeightOptimizer {

    private final ModelEvaluator evaluator;

    public WeightOptimizer(ModelEvaluator evaluator) {
        this.evaluator = evaluator;
    }

    public double optimize(
            List<PlayerGameStats> games,
            int startSeason,
            int endSeason) {

        double bestWeight = Double.NaN;
        double bestMAE = Double.POSITIVE_INFINITY;
        double bestRMSE = Double.POSITIVE_INFINITY;

        System.out.println("\n--- Combined Model Weight Optimization ---");

        System.out.printf("%-15s %-15s %8s %8s%n",
                "Moving Weight", "Season Weight", "MAE", "RMSE");

        // Test all 21 weight combinations
        for (int i = 0; i <= 20; i++) {

            double movingWeight = i / 20.0;
            double seasonWeight = 1 - movingWeight;

            CombinedAverageModel model =
                    new CombinedAverageModel(movingWeight);

            EvaluationResult result = evaluator.evaluate(
                    model, games, startSeason, endSeason
            );

            System.out.printf("%-14.0f%% %-14.0f%% %8.3f %8.3f%n",
                    movingWeight * 100,
                    seasonWeight * 100,
                    result.mae(),
                    result.rmse());

            // Identify the combination with the lowest MAE
            if (result.mae() < bestMAE) {
                bestWeight = movingWeight;
                bestMAE = result.mae();
                bestRMSE = result.rmse();
            }
        }

        if (Double.isNaN(bestWeight)) {
            throw new IllegalStateException("No valid evaluation results.");
        }

        System.out.printf("%n--- Optimal Weight Combination ---%n");
        System.out.printf("Moving average weight: %.0f%%%n", bestWeight * 100);
        System.out.printf("Season average weight: %.0f%%%n", (1 - bestWeight) * 100);
        System.out.printf("MAE:  %.3f%n", bestMAE);
        System.out.printf("RMSE: %.3f%n", bestRMSE);

        return bestWeight;
    }
}