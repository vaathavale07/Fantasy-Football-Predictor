package com.vaathavale07;

import com.vaathavale07.data.DataLoader;
import com.vaathavale07.data.OffensiveSnapHistory;
import com.vaathavale07.data.PlayerGameStats;
import com.vaathavale07.data.ScheduleLoader;
import com.vaathavale07.data.ScoringFormat;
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
import java.util.Map;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Properties;

public class App {
    private static final List<String> POSITIONS = List.of("WR", "RB", "TE", "QB", "K", "DST");
    private static final List<String> SPECIAL_TEAMS = List.of("K", "DST");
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
        if (position.equals("D/ST")) position = "DST";
        if (!POSITIONS.contains(position) && !(mode.equals("ui") && List.of("FLEX", "SUPERFLEX").contains(position))) {
            throw new IllegalArgumentException("Choose WR, RB, TE, QB, K, or DST with -Dfantasy.position.");
        }
        ScoringFormat scoring = ScoringFormat.parse(System.getProperty("fantasy.scoring", "ppr"));
        Path dataDirectory = Path.of("data", "raw");
        ScheduleLoader scheduleLoader = new ScheduleLoader(dataDirectory.resolve("schedules.csv"));
        boolean useSnapShare = Files.exists(dataDirectory.resolve("players.csv"));
        OffensiveSnapHistory snapHistory = useSnapShare
                ? OffensiveSnapHistory.load(dataDirectory, FIRST_SEASON, SEASON)
                : OffensiveSnapHistory.empty();
        Properties coefficients = exportFeatures ? null : loadCoefficients();

        if (mode.equals("ui")) {
            var comparisons = new EnumMap<ScoringFormat, Map<String, StartSit>>(ScoringFormat.class);
            var backtests = new EnumMap<ScoringFormat, Map<String, Map<String, EvaluationResult>>>(ScoringFormat.class);
            var sharedSpecialTeams = new LinkedHashMap<String, PositionModels>();
            for (ScoringFormat format : ScoringFormat.values()) {
                var byPosition = new LinkedHashMap<String, StartSit>();
                var reports = new LinkedHashMap<String, Map<String, EvaluationResult>>();
                System.out.println("Preparing " + format.label() + " projections");
                for (String slot : POSITIONS) {
                    Properties fit = coefficients != null
                            && slot.equals(coefficients.getProperty("position", "WR"))
                            && format.id().equals(coefficients.getProperty("scoring", "ppr"))
                            ? coefficients : null;
                    boolean shared = SPECIAL_TEAMS.contains(slot) && fit == null;
                    PositionModels models = shared ? sharedSpecialTeams.get(slot) : null;
                    if (models == null) {
                        models = fitPosition(slot, snapHistory, useSnapShare, fit, false, format);
                        if (shared) {
                            sharedSpecialTeams.put(slot, models);
                        }
                    }
                    byPosition.put(slot, models.comparison(scheduleLoader, slot, format));
                    reports.put(slot, backtest(models));
                }
                comparisons.put(format, byPosition);
                backtests.put(format, reports);
            }
            FantasyWebApp.open(comparisons, backtests, dataDirectory.resolve("players.csv"), SEASON, week, position, scoring);
            return;
        }

        PositionModels models = fitPosition(position, snapHistory, useSnapShare, coefficients, isBacktest, scoring);
        var games = models.games();
        var extractor = models.extractor();
        var combinedModel = models.combined();
        var regressionModel = models.regression();
        var snapShareModel = models.snaps();
        if (exportFeatures) {
            Path output = Path.of(args[1]);
            Files.createDirectories(output.toAbsolutePath().getParent());
            RegressionFeatureExport.write(output, games, extractor, TRAINING_START, TRAINING_END,
                    SEASON, combinedModel, regressionModel, snapShareModel, scoring);
            System.out.println("Wrote regression features to " + output);
            return;
        }
        if (isBacktest) {
            Path output = args.length == 2 ? Path.of(args[1]) : null;
            try (CSVPrinter csv = output == null ? null : openBacktestCsv(output)) {
                evaluateModels(new ModelEvaluator(extractor), games, combinedModel, regressionModel, snapShareModel, SEASON, position, scoring, csv);
            }
            if (output != null) {
                System.out.println("Wrote backtest predictions to " + output);
            }
            return;
        }

        StartSit comparison = models.comparison(scheduleLoader, position, scoring);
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
                                              boolean useSnapShare, Properties coefficients, boolean verbose, ScoringFormat scoring)
            throws IOException {
        if (coefficients != null && !scoring.id().equals(coefficients.getProperty("scoring", "ppr"))) {
            throw new IllegalArgumentException("Regression coefficients do not match scoring format " + scoring.id());
        }
        var games = DataLoader.loadSeasons(FIRST_SEASON, SEASON, position, scoring);
        var extractor = new FeatureExtractor(games, snapHistory);
        var optimizer = new WeightOptimizer(new ModelEvaluator(extractor));
        double weight = optimizer.optimize(games, TRAINING_START, TRAINING_END, verbose);
        PredictionModel combined = new CombinedAverageModel(weight);
        LinearRegressionModel regression = coefficients == null
                ? LinearRegressionModel.fit(games, extractor, TRAINING_START, TRAINING_END, combined)
                : LinearRegressionModel.fromCoefficients(coefficients, combined, false, position);
        PredictionModel snaps = null;
        if (useSnapShare && !SPECIAL_TEAMS.contains(position)) {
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
        StartSit comparison(ScheduleLoader schedule, String position, ScoringFormat scoring) {
            return new StartSit(games, schedule, extractor, snaps == null ? regression : snaps, SEASON, position, scoring);
        }
    }

    private static Map<String, PredictionModel> evaluationModels(
            PredictionModel combined, PredictionModel regression, PredictionModel snaps) {
        var models = new LinkedHashMap<String, PredictionModel>();
        models.put("Moving Average", new MovingAverageModel());
        models.put("Season Average", new SeasonAverageModel());
        models.put("Combined Average", combined);
        models.put("Linear Regression", regression);
        if (snaps != null) {
            models.put("Regression + Snaps", snaps);
        }
        return models;
    }

    private static Map<String, EvaluationResult> backtest(PositionModels models) {
        var evaluator = new ModelEvaluator(models.extractor());
        var results = new LinkedHashMap<String, EvaluationResult>();
        evaluationModels(models.combined(), models.regression(), models.snaps()).forEach((name, model) ->
                results.put(name, evaluator.evaluate(model, models.games(), SEASON, SEASON, models.combined())));
        return results;
    }

    private static void evaluateModels(
            ModelEvaluator evaluator,
            ArrayList<PlayerGameStats> games,
            PredictionModel combinedModel,
            PredictionModel regressionModel,
            PredictionModel snapShareModel,
            int testSeason,
            String position,
            ScoringFormat scoring, CSVPrinter csv) throws IOException {

        var models = evaluationModels(combinedModel, regressionModel, snapShareModel);
        var results = new LinkedHashMap<String, EvaluationResult>();

        System.out.printf("%n--- Held-out %s Model Evaluation (%d, %s) ---%n", position, testSeason, scoring.label());
        System.out.printf("%-20s %8s %8s %8s %8s%n",
                "Model", "MAE", "RMSE", "Games", "Skipped");

        for (var entry : models.entrySet()) {
            List<ModelEvaluator.GamePrediction> predictions = new ArrayList<>();
            EvaluationResult result = evaluator.evaluate(
                    entry.getValue(), games, testSeason, testSeason, combinedModel,
                    csv == null ? null : predictions::add
            );
            if (csv != null) {
                for (ModelEvaluator.GamePrediction prediction : predictions) {
                    PlayerGameStats game = prediction.game();
                    csv.printRecord(game.getSeason(), game.getWeek(), game.getPlayerId(), game.getPlayerName(),
                            game.getPosition(), game.getTeam(), game.getOpponent(), entry.getKey(),
                            game.getFantasyPoints(), prediction.predictedPpr(), prediction.tierReferencePpr(), scoring.id());
                }
            }
            results.put(entry.getKey(), result);

            System.out.printf("%-20s %8.3f %8.3f %8d %8d%n",
                    entry.getKey(), result.mae(), result.rmse(),
                    result.gamesEvaluated(), result.gamesSkipped());
        }

        System.out.printf("%n--- MAE by Projected Points Tier (Combined Average Reference) ---%n");
        System.out.printf("%-20s %-14s %8s %8s%n",
                "Model", "Projected PPR", "MAE", "Games");

        for (var entry : results.entrySet()) {
            for (EvaluationResult.TierResult tier : entry.getValue().tiers()) {
                String mae = tier.gamesEvaluated() == 0
                        ? "-"
                        : String.format("%.3f", tier.mae());

                System.out.printf("%-20s %-14s %8s %8d%n",
                        entry.getKey(), tier.projectedPprRange(), mae, tier.gamesEvaluated());
            }
        }
    }

    private static CSVPrinter openBacktestCsv(Path output) throws IOException {
        Files.createDirectories(output.toAbsolutePath().getParent());
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader(
                "season", "week", "player_id", "player", "position", "team", "opponent", "model",
                "actual_ppr", "predicted_ppr", "tier_reference_ppr", "scoring"
        ).get();
        return format.print(output, java.nio.charset.StandardCharsets.UTF_8);
    }
}
