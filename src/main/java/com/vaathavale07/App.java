package com.vaathavale07;

import com.vaathavale07.data.DataLoader;
import com.vaathavale07.data.OffensiveSnapHistory;
import com.vaathavale07.data.PlayerGameStats;
import com.vaathavale07.data.ScheduleLoader;
import com.vaathavale07.evaluation.EvaluationResult;
import com.vaathavale07.evaluation.ModelEvaluator;
import com.vaathavale07.evaluation.WeightOptimizer;
import com.vaathavale07.features.FeatureExtractor;
import com.vaathavale07.models.CombinedAverageModel;
import com.vaathavale07.models.LinearRegressionModel;
import com.vaathavale07.models.MovingAverageModel;
import com.vaathavale07.models.PredictionModel;
import com.vaathavale07.models.SeasonAverageModel;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Properties;

public class App {
    private static final List<String> POSITIONS = List.of("WR", "RB", "TE", "QB");
    private static final int FIRST_SEASON = 2020;
    private static final int TRAINING_START = 2021;
    private static final int TRAINING_END = 2025;
    private static final int SEASON = 2026;

    public static void main(String[] args) throws IOException {
        try {
            run(args);
        } catch (IllegalArgumentException error) {
            System.err.println(error.getMessage());
        }
    }

    private static void run(String[] args) throws IOException {
        if (args.length == 0 || args[0].equals("--help")) {
            System.out.println("Usage: compare WEEK PLAYER PLAYER [PLAYER ...] | ui | backtest [CSV_PATH] | export-features CSV_PATH");
            return;
        }

        String mode = args[0];
        boolean isBacktest = mode.equals("backtest");
        boolean exportFeatures = mode.equals("export-features");
        if ((!isBacktest && !exportFeatures && !mode.equals("ui") && !mode.equals("compare"))
                || (mode.equals("compare") && args.length < 4)
                || (mode.equals("ui") && args.length != 1)
                || (isBacktest && args.length > 2)
                || (exportFeatures && args.length != 2)) {
            throw new IllegalArgumentException("Usage: compare WEEK PLAYER PLAYER [PLAYER ...] | ui | backtest [CSV_PATH] | export-features CSV_PATH");
        }
        int week = mode.equals("compare") ? Integer.parseInt(args[1]) : 17;
        if (week < 1 || week > 18) {
            throw new IllegalArgumentException("Choose a regular-season week from 1 to 18.");
        }

        String position = System.getProperty("fantasy.position", mode.equals("ui") ? "FLEX" : "WR").toUpperCase(Locale.ROOT);
        if (!POSITIONS.contains(position) && !(mode.equals("ui") && List.of("FLEX", "SUPERFLEX").contains(position))) {
            throw new IllegalArgumentException("Choose WR, RB, TE, or QB with -Dfantasy.position.");
        }
        Path dataDirectory = Path.of("data", "raw");
        ScheduleLoader scheduleLoader = new ScheduleLoader(dataDirectory.resolve("schedules.csv"));
        boolean useSnapShare = Files.exists(dataDirectory.resolve("players.csv"));
        OffensiveSnapHistory snapHistory = useSnapShare
                ? OffensiveSnapHistory.load(dataDirectory, FIRST_SEASON, SEASON)
                : OffensiveSnapHistory.empty();
        Properties coefficients = exportFeatures ? null : loadCoefficients();

        if (mode.equals("ui")) {
            var comparisons = new LinkedHashMap<String, StartSit>();
            for (String slot : POSITIONS) {
                // A coefficient file is position-specific. Fit the other positions locally.
                Properties fit = coefficients != null && slot.equals(coefficients.getProperty("position", "WR"))
                        ? coefficients : null;
                PositionModels models = fitPosition(slot, snapHistory, useSnapShare, fit, false);
                comparisons.put(slot, models.comparison(scheduleLoader, slot));
            }
            FantasyWebApp.open(comparisons, dataDirectory.resolve("players.csv"), SEASON, week, position);
            return;
        }

        PositionModels models = fitPosition(position, snapHistory, useSnapShare, coefficients, isBacktest);
        var games = models.games();
        var extractor = models.extractor();
        var combinedModel = models.combined();
        var regressionModel = models.regression();
        var snapShareModel = models.snaps();
        if (exportFeatures) {
            Path output = Path.of(args[1]);
            Files.createDirectories(output.toAbsolutePath().getParent());
            RegressionFeatureExport.write(output, games, extractor, TRAINING_START, TRAINING_END,
                    SEASON, combinedModel, regressionModel, snapShareModel);
            System.out.println("Wrote regression features to " + output);
            return;
        }
        if (isBacktest) {
            Path output = args.length == 2 ? Path.of(args[1]) : null;
            try (CSVPrinter csv = output == null ? null : openBacktestCsv(output)) {
                evaluateModels(new ModelEvaluator(extractor), games, combinedModel, regressionModel, snapShareModel, SEASON, position, csv);
            }
            if (output != null) {
                System.out.println("Wrote backtest predictions to " + output);
            }
            return;
        }

        StartSit comparison = models.comparison(scheduleLoader, position);
        var available = comparison.playersBefore(week);
        List<StartSit.Player> selected = new ArrayList<>();
        for (int i = 2; i < args.length; i++) {
            selected.add(comparison.findPlayer(available, args[i]));
        }
        System.out.print(comparison.compare(week, selected));
    }

    private static Properties loadCoefficients() throws IOException {
        String file = System.getProperty("fantasy.coefficients");
        if (file == null) {
            return null;
        }
        var coefficients = new Properties();
        try (var reader = Files.newBufferedReader(Path.of(file))) {
            coefficients.load(reader);
        }
        return coefficients;
    }

    private static PositionModels fitPosition(String position, OffensiveSnapHistory snapHistory,
                                              boolean useSnapShare, Properties coefficients, boolean verbose)
            throws IOException {
        var games = DataLoader.loadSeasons(FIRST_SEASON, SEASON, position);
        var extractor = new FeatureExtractor(games, snapHistory);
        var optimizer = new WeightOptimizer(new ModelEvaluator(extractor));
        double weight = optimizer.optimize(games, TRAINING_START, TRAINING_END, verbose);
        PredictionModel combined = new CombinedAverageModel(weight);
        LinearRegressionModel regression = coefficients == null
                ? LinearRegressionModel.fit(games, extractor, TRAINING_START, TRAINING_END, combined)
                : LinearRegressionModel.fromCoefficients(coefficients, combined, false, position);
        PredictionModel snaps = null;
        if (useSnapShare) {
            if (coefficients == null) {
                snaps = LinearRegressionModel.fitWithSnapShare(games, extractor, TRAINING_START, TRAINING_END, regression);
            } else if (coefficients.containsKey("snaps.intercept")) {
                snaps = LinearRegressionModel.fromCoefficients(coefficients, regression, true, position);
            }
        }
        return new PositionModels(games, extractor, combined, regression, snaps);
    }

    private record PositionModels(ArrayList<PlayerGameStats> games, FeatureExtractor extractor,
                                  PredictionModel combined, PredictionModel regression, PredictionModel snaps) {
        StartSit comparison(ScheduleLoader schedule, String position) {
            return new StartSit(games, schedule, extractor, snaps == null ? regression : snaps, SEASON, position);
        }
    }

    private static void evaluateModels(
            ModelEvaluator evaluator,
            ArrayList<PlayerGameStats> games,
            PredictionModel combinedModel,
            PredictionModel regressionModel,
            PredictionModel snapShareModel,
            int testSeason,
            String position,
            CSVPrinter csv) throws IOException {

        List<String> names = new ArrayList<>(List.of(
                "Moving Average", "Season Average", "Combined Average", "Linear Regression"
        ));
        List<PredictionModel> models = new ArrayList<>(List.of(
                new MovingAverageModel(), new SeasonAverageModel(), combinedModel, regressionModel
        ));
        if (snapShareModel != null) {
            names.add("Regression + Snaps");
            models.add(snapShareModel);
        }
        EvaluationResult[] results = new EvaluationResult[models.size()];

        System.out.printf("%n--- Held-out %s Model Evaluation (%d) ---%n", position, testSeason);
        System.out.printf("%-20s %8s %8s %8s %8s%n",
                "Model", "MAE", "RMSE", "Games", "Skipped");

        for (int i = 0; i < models.size(); i++) {
            List<ModelEvaluator.GamePrediction> predictions = new ArrayList<>();
            EvaluationResult result = evaluator.evaluate(
                    models.get(i), games, testSeason, testSeason, combinedModel,
                    csv == null ? null : predictions::add
            );
            if (csv != null) {
                for (ModelEvaluator.GamePrediction prediction : predictions) {
                    PlayerGameStats game = prediction.game();
                    csv.printRecord(game.getSeason(), game.getWeek(), game.getPlayerId(), game.getPlayerName(),
                            game.getPosition(), game.getTeam(), game.getOpponent(), names.get(i),
                            game.getFantasyPointsPPR(), prediction.predictedPpr(), prediction.tierReferencePpr());
                }
            }
            results[i] = result;

            System.out.printf("%-20s %8.3f %8.3f %8d %8d%n",
                    names.get(i), result.mae(), result.rmse(),
                    result.gamesEvaluated(), result.gamesSkipped());
        }

        System.out.printf("%n--- MAE by Projected PPR Tier (Combined Average Reference) ---%n");
        System.out.printf("%-20s %-14s %8s %8s%n",
                "Model", "Projected PPR", "MAE", "Games");

        for (int i = 0; i < models.size(); i++) {
            for (EvaluationResult.TierResult tier : results[i].tiers()) {
                String mae = tier.gamesEvaluated() == 0
                        ? "-"
                        : String.format("%.3f", tier.mae());

                System.out.printf("%-20s %-14s %8s %8d%n",
                        names.get(i), tier.projectedPprRange(), mae, tier.gamesEvaluated());
            }
        }
    }

    private static CSVPrinter openBacktestCsv(Path output) throws IOException {
        Files.createDirectories(output.toAbsolutePath().getParent());
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader(
                "season", "week", "player_id", "player", "position", "team", "opponent", "model",
                "actual_ppr", "predicted_ppr", "tier_reference_ppr"
        ).get();
        return format.print(output, java.nio.charset.StandardCharsets.UTF_8);
    }
}
