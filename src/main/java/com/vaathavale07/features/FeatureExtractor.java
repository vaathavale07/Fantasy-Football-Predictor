package com.vaathavale07.features;

import com.vaathavale07.data.PlayerGameStats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.function.ToDoubleFunction;

public class FeatureExtractor {

    private final HashMap<String, List<PlayerGameStats>> playerHistories;

    public FeatureExtractor(List<PlayerGameStats> games) {
        playerHistories = new HashMap<>();

        // Group games by player ID
        for (PlayerGameStats game : games) {
            playerHistories.computeIfAbsent(
                    game.getPlayerId(), id -> new ArrayList<>()
            ).add(game);
        }

        // Sort each player's games chronologically
        for (List<PlayerGameStats> history : playerHistories.values()) {
            history.sort(
                    Comparator.comparingInt(PlayerGameStats::getSeason)
                            .thenComparingInt(PlayerGameStats::getWeek)
            );
        }
    }

    public PlayerFeatures extractFeatures(
            String playerId, int season, int week, String opponent) {

        List<PlayerGameStats> history = playerHistories.get(playerId);

        if (history == null) {
            throw new IllegalArgumentException("Unknown player ID: " + playerId);
        }

        List<PlayerGameStats> previousGames = new ArrayList<>();

        // Only use games before the prediction date
        for (PlayerGameStats game : history) {
            if (game.getSeason() < season
                    || (game.getSeason() == season && game.getWeek() < week)) {
                previousGames.add(game);
            }
        }

        return new PlayerFeatures(
                playerId,
                season,
                week,
                opponent,

                average(previousGames, 3, PlayerGameStats::getFantasyPointsPPR),
                average(previousGames, 5, PlayerGameStats::getFantasyPointsPPR),
                average(previousGames, 10, PlayerGameStats::getFantasyPointsPPR),

                average(previousGames, 5, PlayerGameStats::getTargets),
                average(previousGames, 5, PlayerGameStats::getReceptions),
                average(previousGames, 5, PlayerGameStats::getReceivingYards),
                average(previousGames, 5, PlayerGameStats::getReceivingTouchdowns),

                average(previousGames, 5, PlayerGameStats::getTargetShare),
                average(previousGames, 5, PlayerGameStats::getAirYards),
                average(previousGames, 5, PlayerGameStats::getYardsAfterCatch)
        );
    }

    // Calculate an average over the last n games
    private double average(
            List<PlayerGameStats> games,
            int n,
            ToDoubleFunction<PlayerGameStats> statistic) {

        int start = Math.max(0, games.size() - n);

        double sum = 0;
        int count = 0;

        for (int i = start; i < games.size(); i++) {
            double value = statistic.applyAsDouble(games.get(i));

            if (!Double.isNaN(value)) {
                sum += value;
                count++;
            }
        }

        return count == 0 ? Double.NaN : sum / count;
    }
}