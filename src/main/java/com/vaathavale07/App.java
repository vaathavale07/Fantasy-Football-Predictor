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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.List;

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
            System.out.println("Usage: compare WEEK PLAYER PLAYER [PLAYER ...] | ui | backtest");
            return;
        }

        String mode = args[0];
        boolean isBacktest = mode.equals("backtest");
        if ((!isBacktest && !mode.equals("ui") && !mode.equals("compare"))
                || (mode.equals("compare") && args.length < 4)
                || (!mode.equals("compare") && args.length != 1)) {
            throw new IllegalArgumentException("Usage: compare WEEK PLAYER PLAYER [PLAYER ...] | ui | backtest");
        }
        if (mode.equals("ui") && GraphicsEnvironment.isHeadless()) {
            throw new IllegalArgumentException("The desktop app needs a graphical session. Use compare in this terminal.");
        }

        int week = mode.equals("compare") ? Integer.parseInt(args[1]) : 17;
        if (week < 1 || week > 18) {
            throw new IllegalArgumentException("Choose a regular-season week from 1 to 18.");
        }

        int firstDataSeason = 2020;
        int testSeason = 2026;
        Path dataDirectory = Path.of("data", "raw");
        ArrayList<PlayerGameStats> games = DataLoader.loadSeasons(firstDataSeason, testSeason);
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
        LinearRegressionModel regressionModel = LinearRegressionModel.fit(
                games, extractor, trainingStart, trainingEnd, combinedModel
        );
        PredictionModel snapShareModel = useSnapShare
                ? LinearRegressionModel.fitWithSnapShare(
                        games, extractor, trainingStart, trainingEnd, regressionModel
                )
                : null;
        if (isBacktest) {
            evaluateModels(evaluator, games, combinedModel, regressionModel, snapShareModel, testSeason);
            return;
        }

        PredictionModel starterModel = snapShareModel == null ? regressionModel : snapShareModel;
        StartSit comparison = new StartSit(games, scheduleLoader, extractor, starterModel, testSeason);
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
            int testSeason) {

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

        System.out.printf("%n--- Held-out Model Evaluation (%d) ---%n", testSeason);
        System.out.printf("%-20s %8s %8s %8s %8s%n",
                "Model", "MAE", "RMSE", "Games", "Skipped");

        for (int i = 0; i < models.size(); i++) {
            EvaluationResult result = evaluator.evaluate(
                    models.get(i), games, testSeason, testSeason, combinedModel
            );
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
}