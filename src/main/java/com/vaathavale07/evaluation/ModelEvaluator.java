package com.vaathavale07.evaluation;

import com.vaathavale07.data.PlayerGameStats;
import com.vaathavale07.features.FeatureExtractor;
import com.vaathavale07.features.PlayerFeatures;
import com.vaathavale07.models.PredictionModel;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

public class ModelEvaluator {

    private static final List<ScoringTier> SCORING_TIERS = List.of(
            new ScoringTier("<5", 5),
            new ScoringTier("5 to <10", 10),
            new ScoringTier("10 to <15", 15),
            new ScoringTier("15+", Double.POSITIVE_INFINITY)
    );

    private final FeatureExtractor extractor;
    private final Map<PlayerGameStats, PlayerFeatures> featureCache = new HashMap<>();

    public ModelEvaluator(FeatureExtractor extractor) {
        this.extractor = extractor;
    }

    public EvaluationResult evaluate(
            PredictionModel model,
            List<PlayerGameStats> games,
            int startSeason,
            int endSeason) {
        return evaluate(model, games, startSeason, endSeason, model);
    }

    public EvaluationResult evaluate(
            PredictionModel model,
            List<PlayerGameStats> games,
            int startSeason,
            int endSeason,
            PredictionModel tierReference) {
        return evaluate(model, games, startSeason, endSeason, tierReference, null);
    }

    public EvaluationResult evaluate(
            PredictionModel model,
            List<PlayerGameStats> games,
            int startSeason,
            int endSeason,
            PredictionModel tierReference,
            Consumer<GamePrediction> onPrediction) {

        double absoluteErrorSum = 0;
        double squaredErrorSum = 0;
        double[] tierErrorSums = new double[SCORING_TIERS.size()];
        int[] tierCounts = new int[SCORING_TIERS.size()];

        int count = 0;
        int skipped = 0;

        for (PlayerGameStats game : games) {
            if (game.getSeason() < startSeason || game.getSeason() > endSeason) {
                continue;
            }

            PlayerFeatures features = featureCache.computeIfAbsent(game, row -> extractor.extractFeatures(
                    row.getPlayerId(), row.getSeason(), row.getWeek(), row.getOpponent()
            ));

            double prediction = model.predict(features);
            double actual = game.getFantasyPoints();

            boolean evaluated = Double.isFinite(prediction) && Double.isFinite(actual);
            double tierProjection = Double.NaN;
            if (evaluated || onPrediction != null) {
                tierProjection = tierReference == model ? prediction : tierReference.predict(features);
            }
            if (onPrediction != null) {
                onPrediction.accept(new GamePrediction(game, prediction, tierProjection));
            }
            if (!evaluated) {
                skipped++;
                continue;
            }

            double error = prediction - actual;
            double absoluteError = Math.abs(error);
            absoluteErrorSum += absoluteError;
            squaredErrorSum += error * error;
            count++;

            if (Double.isFinite(tierProjection)) {
                int tierIndex = scoringTierIndex(tierProjection);
                tierErrorSums[tierIndex] += absoluteError;
                tierCounts[tierIndex]++;
            }
        }

        double mae = count == 0 ? Double.NaN : absoluteErrorSum / count;
        double rmse = count == 0 ? Double.NaN : Math.sqrt(squaredErrorSum / count);

        List<EvaluationResult.TierResult> tiers = new ArrayList<>();
        for (int i = 0; i < SCORING_TIERS.size(); i++) {
            int tierCount = tierCounts[i];
            double tierMae = tierCount == 0 ? Double.NaN : tierErrorSums[i] / tierCount;
            tiers.add(new EvaluationResult.TierResult(
                    SCORING_TIERS.get(i).label(), tierMae, tierCount
            ));
        }

        return new EvaluationResult(mae, rmse, count, skipped, tiers);
    }

    private static int scoringTierIndex(double projection) {
        for (int i = 0; i < SCORING_TIERS.size() - 1; i++) {
            if (projection < SCORING_TIERS.get(i).upperBound()) {
                return i;
            }
        }
        return SCORING_TIERS.size() - 1;
    }

    public record GamePrediction(
            PlayerGameStats game, double predictedPpr, double tierReferencePpr) {}

    private record ScoringTier(String label, double upperBound) {}
}
