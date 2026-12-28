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
        return optimize(games, startSeason, endSeason, true);
    }

    public double optimize(
            List<PlayerGameStats> games, int startSeason, int endSeason, boolean verbose) {

        int bestPercent = -1;
        double bestMae = Double.POSITIVE_INFINITY;
        double bestRmse = Double.NaN;

        int lower = 0;
        int upper = 100;

        if (verbose) {
            System.out.printf("%n--- Combined Model Weight Tuning (%d-%d) ---%n",
                    startSeason, endSeason);
            System.out.printf("%-15s %-15s %8s %8s%n",
                    "Moving Weight", "Season Weight", "MAE", "RMSE");
        }

        for (int step : new int[] {5, 1}) {
            for (int percent = lower; percent <= upper; percent += step) {
                if (step == 1 && percent % 5 == 0) {
                    continue; // Already evaluated in the coarse search.
                }

                CombinedAverageModel model = new CombinedAverageModel(percent / 100.0);
                EvaluationResult result = evaluator.evaluate(
                        model, games, startSeason, endSeason
                );

                if (verbose) {
                    System.out.printf("%14d%% %14d%% %8.3f %8.3f%n",
                            percent, 100 - percent, result.mae(), result.rmse());
                }

                if (result.mae() < bestMae) {
                    bestPercent = percent;
                    bestMae = result.mae();
                    bestRmse = result.rmse();
                }
            }

            if (bestPercent < 0) {
                throw new IllegalStateException("No valid evaluation results.");
            }

            lower = Math.max(0, bestPercent - 4);
            upper = Math.min(100, bestPercent + 4);
        }

        if (verbose) {
            System.out.printf("%nBest weight: %d%% moving / %d%% season%n",
                    bestPercent, 100 - bestPercent);
            System.out.printf("Tuning MAE: %.3f | Tuning RMSE: %.3f%n", bestMae, bestRmse);
        }

        return bestPercent / 100.0;
    }
}
