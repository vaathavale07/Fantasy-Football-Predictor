package com.vaathavale07.models;

import com.vaathavale07.data.PlayerGameStats;
import com.vaathavale07.features.FeatureExtractor;
import com.vaathavale07.features.PlayerFeatures;

import java.util.Arrays;
import java.util.List;
import java.util.Properties;

public class LinearRegressionModel implements PredictionModel {

    private static final SeasonAverageModel SEASON_AVERAGE = new SeasonAverageModel();
    private static final List<String> WR_INPUT_NAMES = List.of(
            "intercept", "avg_ppr_last5", "avg_ppr_last10", "season_average_ppr",
            "avg_targets_last5", "opponent_avg_wr_ppr", "avg_offensive_snap_share_last5"
    );
    private static final List<String> RB_INPUT_NAMES = List.of(
            "intercept", "avg_ppr_last5", "avg_ppr_last10", "season_average_ppr",
            "avg_targets_last5", "opponent_avg_rb_ppr", "avg_carries_last5", "avg_offensive_snap_share_last5"
    );

    private static final List<String> TE_INPUT_NAMES = List.of(
            "intercept", "avg_ppr_last5", "avg_ppr_last10", "season_average_ppr",
            "avg_targets_last5", "opponent_avg_te_ppr", "avg_offensive_snap_share_last5"
    );

    private static final List<String> QB_INPUT_NAMES = List.of(
            "intercept", "avg_ppr_last5", "avg_ppr_last10", "season_average_ppr",
            "avg_passing_attempts_last5", "opponent_avg_qb_ppr", "avg_passing_yards_last5",
            "avg_rushing_yards_last5", "avg_offensive_snap_share_last5"
    );

    public static List<String> inputNames(String position) {
        return switch (position) {
            case "WR" -> WR_INPUT_NAMES;
            case "RB" -> RB_INPUT_NAMES;
            case "TE" -> TE_INPUT_NAMES;
            case "QB" -> QB_INPUT_NAMES;
            case "K", "DST" -> List.of("intercept", "avg_ppr_last5", "avg_ppr_last10",
                    "season_average_ppr", "opponent_avg_" + position.toLowerCase(java.util.Locale.ROOT)
                            + "_points", "avg_offensive_snap_share_last5");
            default -> throw new IllegalArgumentException("Unsupported regression position: " + position);
        };
    }

    private final double[] coefficients;
    private final PredictionModel fallback;
    private final boolean includeSnapShare;

    private LinearRegressionModel(
            double[] coefficients, PredictionModel fallback, boolean includeSnapShare) {
        this.coefficients = coefficients;
        this.fallback = fallback;
        this.includeSnapShare = includeSnapShare;
    }

    public static LinearRegressionModel fit(
            List<PlayerGameStats> games,
            FeatureExtractor extractor,
            int startSeason,
            int endSeason,
            PredictionModel fallback) {

        return fit(games, extractor, startSeason, endSeason, fallback, false);
    }

    public static LinearRegressionModel fitWithSnapShare(
            List<PlayerGameStats> games,
            FeatureExtractor extractor,
            int startSeason,
            int endSeason,
            LinearRegressionModel fallback) {
        return fit(games, extractor, startSeason, endSeason, fallback, true);
    }

    public static LinearRegressionModel fromCoefficients(
            Properties properties, PredictionModel fallback, boolean includeSnapShare, String position) {
        if (!"1".equals(properties.getProperty("schema"))) {
            throw new IllegalArgumentException("Unsupported regression coefficient schema.");
        }

        if (!position.equals(properties.getProperty("position", "WR"))) {
            throw new IllegalArgumentException("Regression coefficients do not match position " + position);
        }
        List<String> names = inputNames(position);
        String prefix = includeSnapShare ? "snaps." : "standard.";
        int inputCount = names.size() - (includeSnapShare ? 0 : 1);
        double[] coefficients = new double[inputCount];
        for (int i = 0; i < inputCount; i++) {
            String key = prefix + names.get(i);
            String value = properties.getProperty(key);
            if (value == null) {
                throw new IllegalArgumentException("Missing coefficient: " + key);
            }
            coefficients[i] = Double.parseDouble(value);
            if (!Double.isFinite(coefficients[i])) {
                throw new IllegalArgumentException("Invalid coefficient: " + key);
            }
        }
        return new LinearRegressionModel(coefficients, fallback, includeSnapShare);
    }

    private static LinearRegressionModel fit(
            List<PlayerGameStats> games,
            FeatureExtractor extractor,
            int startSeason,
            int endSeason,
            PredictionModel fallback,
            boolean includeSnapShare) {

        int inputCount = inputNames(games.getFirst().getPosition()).size() - (includeSnapShare ? 0 : 1);
        double[][] upper = new double[inputCount][inputCount];
        double[] transformedTargets = new double[inputCount];
        int trainingRows = 0;

        for (PlayerGameStats game : games) {
            if (game.getSeason() < startSeason || game.getSeason() > endSeason
                    || !Double.isFinite(game.getFantasyPoints())) {
                continue;
            }

            PlayerFeatures features = extractor.extractFeatures(
                    game.getPlayerId(), game.getSeason(), game.getWeek(), game.getOpponent()
            );
            double[] inputs = inputsFor(features, includeSnapShare);
            if (allFinite(inputs)) {
                addTrainingRow(upper, transformedTargets, inputs, game.getFantasyPoints());
                trainingRows++;
            }
        }

        if (trainingRows < inputCount) {
            throw new IllegalArgumentException("Too few game records to fit linear regression.");
        }

        double[] coefficients = new double[inputCount];
        for (int row = inputCount - 1; row >= 0; row--) {
            if (Math.abs(upper[row][row]) < 1e-10) {
                throw new IllegalArgumentException("Regression training features are linearly dependent.");
            }

            double value = transformedTargets[row];
            for (int column = row + 1; column < upper.length; column++) {
                value -= upper[row][column] * coefficients[column];
            }
            coefficients[row] = value / upper[row][row];
        }

        return new LinearRegressionModel(coefficients, fallback, includeSnapShare);
    }

    @Override
    public double predict(PlayerFeatures features) {
        double[] inputs = inputsFor(features, includeSnapShare);
        if (!allFinite(inputs)) {
            return fallback.predict(features);
        }

        double prediction = 0;
        for (int i = 0; i < coefficients.length; i++) {
            prediction += coefficients[i] * inputs[i];
        }
        return prediction;
    }

    public static double[] inputsFor(PlayerFeatures features, boolean includeSnapShare) {
        double[] standard = {
                1.0,
                features.avgPPRLast5(),
                features.avgPPRLast10(),
                SEASON_AVERAGE.predict(features),
                "QB".equals(features.position()) ? features.avgPassingAttemptsLast5() : features.avgTargetsLast5(),
                features.opponentAvgPPRAllowed()
        };
        if (List.of("K", "DST").contains(features.position())) {
            // Special-teams models use scoring history and matchup rather than receiving workload.
            standard[4] = standard[5];
            standard = Arrays.copyOf(standard, standard.length - 1);
        } else if ("RB".equals(features.position())) {
            standard = Arrays.copyOf(standard, standard.length + 1);
            standard[standard.length - 1] = features.avgCarriesLast5();
        } else if ("QB".equals(features.position())) {
            standard = Arrays.copyOf(standard, standard.length + 2);
            standard[standard.length - 2] = features.avgPassingYardsLast5();
            standard[standard.length - 1] = features.avgRushingYardsLast5();
        }
        if (!includeSnapShare) {
            return standard;
        }

        double[] extended = Arrays.copyOf(standard, standard.length + 1);
        extended[standard.length] = features.avgOffensiveSnapShareLast5();
        return extended;
    }

    private static boolean allFinite(double[] values) {
        for (double value : values) {
            if (!Double.isFinite(value)) {
                return false;
            }
        }
        return true;
    }

    // Maintain the triangular factor of the design matrix with Givens rotations.
    // Apply the same rotations to the targets so back substitution gives the fit.
    private static void addTrainingRow(
            double[][] upper, double[] transformedTargets, double[] inputs, double target) {
        for (int row = 0; row < upper.length; row++) {
            double diagonal = upper[row][row];
            double magnitude = Math.hypot(diagonal, inputs[row]);
            if (magnitude == 0) {
                continue;
            }

            double cosine = diagonal / magnitude;
            double sine = inputs[row] / magnitude;
            upper[row][row] = magnitude;

            for (int column = row + 1; column < upper.length; column++) {
                double entry = upper[row][column];
                upper[row][column] = cosine * entry + sine * inputs[column];
                inputs[column] = -sine * entry + cosine * inputs[column];
            }

            double previousTarget = transformedTargets[row];
            transformedTargets[row] = cosine * previousTarget + sine * target;
            target = -sine * previousTarget + cosine * target;
        }
    }
}
