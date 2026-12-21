package com.vaathavale07;

import com.vaathavale07.data.DataLoader;
import com.vaathavale07.data.PlayerGameStats;
import com.vaathavale07.data.ScheduleLoader;
import com.vaathavale07.features.FeatureExtractor;
import com.vaathavale07.features.PlayerFeatures;
import com.vaathavale07.models.PredictionModel;
import com.vaathavale07.models.MovingAverageModel;
import com.vaathavale07.models.SeasonAverageModel;
import com.vaathavale07.models.CombinedAverageModel;
import com.vaathavale07.evaluation.EvaluationResult;
import com.vaathavale07.evaluation.ModelEvaluator;
import com.vaathavale07.evaluation.WeightOptimizer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;

public class App {

    public static void main(String[] args) throws IOException {

        ArrayList<PlayerGameStats> games = DataLoader.loadSeasons(2020, 2026);

        ScheduleLoader scheduleLoader = new ScheduleLoader(
                Path.of("data/raw/schedules.csv")
        );

        FeatureExtractor extractor = new FeatureExtractor(games);

        // Evaluate prediction models
        evaluateModels(extractor, games);
        ModelEvaluator evaluator = new ModelEvaluator(extractor);
        WeightOptimizer optimizer = new WeightOptimizer(evaluator);
        
        double optimalWeight = optimizer.optimize(games, 2021, 2025);

        // Select a player and prediction week
        String playerName = "Ja'Marr Chase";
        String team = "CIN";
        int season = 2025;
        int week = 9;

        // Check for a bye week
        boolean byeWeek = scheduleLoader.isByeWeek(team, season, week);

        String opponent = byeWeek
                ? "BYE"
                : scheduleLoader.getMatchup(team, season, week)
                        .orElseThrow()
                        .opponent();

        // Find the player's ID
        String playerId = null;

        for (PlayerGameStats game : games) {
            if (game.getPlayerName().equalsIgnoreCase(playerName)) {
                playerId = game.getPlayerId();
                break;
            }
        }

        if (playerId == null) {
            System.out.println("Player not found.");
            return;
        }

        PlayerFeatures features = extractor.extractFeatures(
                playerId, season, week, opponent
        );

        // Matchup information
        System.out.printf("%n--- Matchup Information ---%n");
        System.out.printf("Player:   %s%n", playerName);
        System.out.printf("Team:     %s%n", team);
        System.out.printf("Opponent: %s%n", opponent);
        System.out.printf("Season:   %d%n", season);
        System.out.printf("Week:     %d%n", week);

        // Recent fantasy performance
        System.out.printf("%n--- Recent Fantasy Performance ---%n");

        System.out.printf("Average PPR (last 3 games):  %.2f%n",
                features.avgPPRLast3());
        System.out.printf("Average PPR (last 5 games):  %.2f%n",
                features.avgPPRLast5());
        System.out.printf("Average PPR (last 10 games): %.2f%n",
                features.avgPPRLast10());

        // Receiving statistics
        System.out.printf("%n--- Receiving Statistics (Last 5 Games) ---%n");

        System.out.printf("Average targets:            %.2f%n",
                features.avgTargetsLast5());
        System.out.printf("Average receptions:         %.2f%n",
                features.avgReceptionsLast5());
        System.out.printf("Average receiving yards:    %.2f%n",
                features.avgReceivingYardsLast5());
        System.out.printf("Average touchdowns:         %.2f%n",
                features.avgReceivingTouchdownsLast5());

        // Advanced statistics
        System.out.printf("%n--- Advanced Statistics (Last 5 Games) ---%n");

        System.out.printf("Average target share:       %.2f%%%n",
                features.avgTargetShareLast5() * 100);
        System.out.printf("Average air yards:          %.2f%n",
                features.avgAirYardsLast5());
        System.out.printf("Average yards after catch:  %.2f%n",
                features.avgYardsAfterCatchLast5());

        // Current season statistics
        System.out.printf("%n--- Season-to-Date Statistics ---%n");

        System.out.printf("Games played: %d%n",
                features.seasonGamesPlayed());

        if (features.seasonGamesPlayed() > 0) {

            System.out.printf("Average PPR points:      %.2f%n",
                    features.seasonAvgPPR());
            System.out.printf("Average targets:         %.2f%n",
                    features.seasonAvgTargets());
            System.out.printf("Average receptions:      %.2f%n",
                    features.seasonAvgReceptions());
            System.out.printf("Average receiving yards: %.2f%n",
                    features.seasonAvgReceivingYards());
            System.out.printf("Average touchdowns:      %.2f%n",
                    features.seasonAvgReceivingTouchdowns());
            System.out.printf("Average target share:    %.2f%%%n",
                    features.seasonAvgTargetShare() * 100);

        } else {
            System.out.println("No current-season games played.");
        }

        // Previous season statistics
        System.out.printf("%n--- Previous Season Statistics ---%n");

        System.out.printf("Games played: %d%n",
                features.previousSeasonGamesPlayed());

        if (features.previousSeasonGamesPlayed() > 0) {
            System.out.printf("Average PPR points: %.2f%n",
                    features.previousSeasonAvgPPR());
        } else {
            System.out.println("No previous-season games available.");
        }

        if (!byeWeek) {

            // Defensive matchup statistics
            System.out.printf("%n--- Opponent Defense (Last 5 Games) ---%n");

            System.out.printf("Average WR PPR allowed:        %.2f%n",
                    features.opponentAvgPPRAllowed());
            System.out.printf("Average WR yards allowed:      %.2f%n",
                    features.opponentAvgReceivingYardsAllowed());
            System.out.printf("Average WR receptions allowed: %.2f%n",
                    features.opponentAvgReceptionsAllowed());
            System.out.printf("Average WR touchdowns allowed: %.2f%n",
                    features.opponentAvgReceivingTouchdownsAllowed());

            // Initialize prediction models
            PredictionModel movingModel = new MovingAverageModel();
            PredictionModel seasonModel = new SeasonAverageModel();
            PredictionModel combinedModel = new CombinedAverageModel(optimalWeight);

            // Display fantasy predictions
            System.out.printf("%n--- Fantasy Predictions ---%n");

            System.out.printf("Moving average:   %.2f PPR points%n",
                    movingModel.predict(features));

            System.out.printf("Season average:   %.2f PPR points%n",
                    seasonModel.predict(features));

            System.out.printf("Combined average: %.2f PPR points%n",
                    combinedModel.predict(features));

        } else {
            System.out.println("\nBye week — No defensive matchup or prediction.");
        }
    }

    // Evaluate prediction models against historical performances
    private static void evaluateModels(
            FeatureExtractor extractor,
            ArrayList<PlayerGameStats> games) {

        ModelEvaluator evaluator = new ModelEvaluator(extractor);

        String[] names = {
                "Moving Average",
                "Season Average",
                "Combined Average"
        };

        PredictionModel[] models = {
                new MovingAverageModel(),
                new SeasonAverageModel(),
                new CombinedAverageModel(0.6)
        };

        System.out.println("\n--- Historical Model Evaluation (2021-2025) ---");

        System.out.printf("%-20s %8s %8s %8s %8s%n",
                "Model", "MAE", "RMSE", "Games", "Skipped");

        for (int i = 0; i < models.length; i++) {

            EvaluationResult result = evaluator.evaluate(
                    models[i], games, 2021, 2025
            );

            System.out.printf("%-20s %8.3f %8.3f %8d %8d%n",
                    names[i],
                    result.mae(),
                    result.rmse(),
                    result.gamesEvaluated(),
                    result.gamesSkipped());
        }
    }
}