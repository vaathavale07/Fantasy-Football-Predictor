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
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class App {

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
        if (mode.equals("ui") && GraphicsEnvironment.isHeadless()) {
            throw new IllegalArgumentException("The desktop app needs a graphical session. Use compare in this terminal.");
        }

        int week = mode.equals("compare") ? Integer.parseInt(args[1]) : 17;
        if (week < 1 || week > 18) {
            throw new IllegalArgumentException("Choose a regular-season week from 1 to 18.");
        }

        String position = System.getProperty("fantasy.position", "WR").toUpperCase(java.util.Locale.ROOT);
        if (!List.of("WR", "RB").contains(position)) {
            throw new IllegalArgumentException("Choose WR or RB with -Dfantasy.position.");
        }
        int firstDataSeason = 2020;
        int testSeason = 2026;
        Path dataDirectory = Path.of("data", "raw");
        ArrayList<PlayerGameStats> games = DataLoader.loadSeasons(firstDataSeason, testSeason, position);
        ScheduleLoader scheduleLoader = new ScheduleLoader(
                dataDirectory.resolve("schedules.csv")
        );
        boolean useSnapShare = Files.exists(dataDirectory.resolve("players.csv"));
        OffensiveSnapHistory snapHistory = useSnapShare
                ? OffensiveSnapHistory.load(dataDirectory, firstDataSeason, testSeason)
                : OffensiveSnapHistory.empty();
        FeatureExtractor extractor = new FeatureExtractor(games, snapHistory);

        ModelEvaluator evaluator = new ModelEvaluator(extractor);
        WeightOptimizer optimizer = new WeightOptimizer(evaluator);
        int trainingStart = 2021;
        int trainingEnd = 2025;
        double optimalWeight = optimizer.optimize(games, trainingStart, trainingEnd, isBacktest);
        PredictionModel combinedModel = new CombinedAverageModel(optimalWeight);
        String coefficientFile = System.getProperty("fantasy.coefficients");
        Properties coefficients = null;
        if (coefficientFile != null && !exportFeatures) {
            coefficients = new Properties();
            try (var reader = Files.newBufferedReader(Path.of(coefficientFile))) {
                coefficients.load(reader);
            }
        }

        LinearRegressionModel regressionModel = coefficients == null
                ? LinearRegressionModel.fit(games, extractor, trainingStart, trainingEnd, combinedModel)
                : LinearRegressionModel.fromCoefficients(coefficients, combinedModel, false, position);
        PredictionModel snapShareModel = null;
        if (useSnapShare) {
            if (coefficients == null) {
                snapShareModel = LinearRegressionModel.fitWithSnapShare(
                        games, extractor, trainingStart, trainingEnd, regressionModel
                );
            } else if (coefficients.containsKey("snaps.intercept")) {
                snapShareModel = LinearRegressionModel.fromCoefficients(coefficients, regressionModel, true, position);
            }
        }

        if (exportFeatures) {
            Path output = Path.of(args[1]);
            Files.createDirectories(output.toAbsolutePath().getParent());
            RegressionFeatureExport.write(output, games, extractor, trainingStart, trainingEnd,
                    testSeason, combinedModel, regressionModel, snapShareModel);
            System.out.println("Wrote regression features to " + output);
            return;
        }
        if (isBacktest) {
            Path output = args.length == 2 ? Path.of(args[1]) : null;
            try (CSVPrinter csv = output == null ? null : openBacktestCsv(output)) {
                evaluateModels(evaluator, games, combinedModel, regressionModel, snapShareModel, testSeason, position, csv);
            }
            if (output != null) {
                System.out.println("Wrote backtest predictions to " + output);
            }
            return;
        }

        PredictionModel starterModel = snapShareModel == null ? regressionModel : snapShareModel;
        StartSit comparison = new StartSit(games, scheduleLoader, extractor, starterModel, testSeason, position);
        if (mode.equals("ui")) {
            StartSitWindow.open(comparison, week);
            return;
        }

        var available = comparison.playersBefore(week);
        List<StartSit.Player> selected = new ArrayList<>();
        for (int i = 2; i < args.length; i++) {
            selected.add(comparison.findPlayer(available, args[i]));
        }
        System.out.print(comparison.compare(week, selected));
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
