package com.vaathavale07.evaluation;

import com.vaathavale07.data.PlayerGameStats;
import com.vaathavale07.features.FeatureExtractor;
import com.vaathavale07.features.PlayerFeatures;
import com.vaathavale07.models.PredictionModel;

import java.util.List;

public class ModelEvaluator {

    private final FeatureExtractor extractor;

    public ModelEvaluator(FeatureExtractor extractor) {
        this.extractor = extractor;
    }

    public EvaluationResult evaluate(
            PredictionModel model,
            List<PlayerGameStats> games,
            int startSeason,
            int endSeason) {

        double absoluteErrorSum = 0;
        double squaredErrorSum = 0;

        int count = 0;
        int skipped = 0;

        for (PlayerGameStats game : games) {

            // Only evaluate games within the specified seasons
            if (game.getSeason() < startSeason
                    || game.getSeason() > endSeason) {
                continue;
            }

            PlayerFeatures features = extractor.extractFeatures(
                    game.getPlayerId(),
                    game.getSeason(),
                    game.getWeek(),
                    game.getOpponent()
            );

            double prediction = model.predict(features);
            double actual = game.getFantasyPointsPPR();

            // Skip games with insufficient data
            if (!Double.isFinite(prediction) || !Double.isFinite(actual)) {
                skipped++;
                continue;
            }

            double error = prediction - actual;

            absoluteErrorSum += Math.abs(error);
            squaredErrorSum += error * error;

            count++;
        }

        double mae = count == 0
                ? Double.NaN
                : absoluteErrorSum / count;

        double rmse = count == 0
                ? Double.NaN
                : Math.sqrt(squaredErrorSum / count);

        return new EvaluationResult(mae, rmse, count, skipped);
    }
}