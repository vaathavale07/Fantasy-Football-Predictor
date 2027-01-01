package com.vaathavale07.features;

import com.vaathavale07.data.OffensiveSnapHistory;
import com.vaathavale07.data.PlayerGameStats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;

public class FeatureExtractor {

    private final HashMap<String, List<PlayerGameStats>> playerHistories;
    private final HashMap<String, List<PlayerGameStats>> defenseHistories;

    private final OffensiveSnapHistory snapHistory;

    public FeatureExtractor(List<PlayerGameStats> games) {
        this(games, OffensiveSnapHistory.empty());
    }

    public FeatureExtractor(List<PlayerGameStats> games, OffensiveSnapHistory snapHistory) {
        this.snapHistory = snapHistory;
        playerHistories = new HashMap<>();
        defenseHistories = new HashMap<>();

        // Group games by player and opposing defense
        for (PlayerGameStats game : games) {

            playerHistories.computeIfAbsent(
                    game.getPlayerId(), id -> new ArrayList<>()
            ).add(game);

            defenseHistories.computeIfAbsent(
                    game.getOpponent(), team -> new ArrayList<>()
            ).add(game);
        }

        // Sort player histories chronologically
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
        List<PlayerGameStats> currentSeasonGames = new ArrayList<>();
        List<PlayerGameStats> previousSeasonGames = new ArrayList<>();

        // Organize historical games before the prediction week
        for (PlayerGameStats game : history) {

            if (!isBefore(game, season, week)) {
                continue;
            }

            previousGames.add(game);

            if (game.getSeason() == season) {
                currentSeasonGames.add(game);
            } else if (game.getSeason() == season - 1) {
                previousSeasonGames.add(game);
            }
        }

        return new PlayerFeatures(
                playerId,
                season,
                week,
                opponent,
                history.getFirst().getPosition(),
                average(previousGames, 5, PlayerGameStats::getCarries),
                average(previousGames, 5, PlayerGameStats::getPassingAttempts),
                average(previousGames, 5, PlayerGameStats::getPassingYards),
                average(previousGames, 5, PlayerGameStats::getRushingYards),

                // Recent fantasy production
                average(previousGames, 3, PlayerGameStats::getFantasyPointsPPR),
                average(previousGames, 5, PlayerGameStats::getFantasyPointsPPR),
                average(previousGames, 10, PlayerGameStats::getFantasyPointsPPR),
                snapHistory.averageLastFive(playerId, season, week),

                // Recent receiving statistics
                average(previousGames, 5, PlayerGameStats::getTargets),
                average(previousGames, 5, PlayerGameStats::getReceptions),
                average(previousGames, 5, PlayerGameStats::getReceivingYards),
                average(previousGames, 5, PlayerGameStats::getReceivingTouchdowns),

                // Advanced statistics
                average(previousGames, 5, PlayerGameStats::getTargetShare),
                average(previousGames, 5, PlayerGameStats::getAirYards),
                average(previousGames, 5, PlayerGameStats::getYardsAfterCatch),

                // Current season statistics
                currentSeasonGames.size(),
                average(currentSeasonGames, currentSeasonGames.size(),
                        PlayerGameStats::getFantasyPointsPPR),
                average(currentSeasonGames, currentSeasonGames.size(),
                        PlayerGameStats::getTargets),
                average(currentSeasonGames, currentSeasonGames.size(),
                        PlayerGameStats::getReceptions),
                average(currentSeasonGames, currentSeasonGames.size(),
                        PlayerGameStats::getReceivingYards),
                average(currentSeasonGames, currentSeasonGames.size(),
                        PlayerGameStats::getReceivingTouchdowns),
                average(currentSeasonGames, currentSeasonGames.size(),
                        PlayerGameStats::getTargetShare),

                // Previous season statistics
                previousSeasonGames.size(),
                average(previousSeasonGames, previousSeasonGames.size(),
                        PlayerGameStats::getFantasyPointsPPR),

                // Defensive matchup statistics
                defenseAverage(opponent, season, week, 5,
                        PlayerGameStats::getFantasyPointsPPR),
                defenseAverage(opponent, season, week, 5,
                        PlayerGameStats::getReceivingYards),
                defenseAverage(opponent, season, week, 5,
                        PlayerGameStats::getReceptions),
                defenseAverage(opponent, season, week, 5,
                        PlayerGameStats::getReceivingTouchdowns)
        );
    }

    // Check whether a game occurred before the prediction week
    private boolean isBefore(PlayerGameStats game, int season, int week) {
        return game.getSeason() < season
                || (game.getSeason() == season && game.getWeek() < week);
    }

    // Calculate a player's average statistic over their last n games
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

    // Calculate a defense's average statistic allowed over its last n games
    private double defenseAverage(
            String opponent,
            int season,
            int week,
            int n,
            ToDoubleFunction<PlayerGameStats> statistic) {

        List<PlayerGameStats> history = defenseHistories.get(opponent);

        if (history == null) {
            return Double.NaN;
        }

        TreeMap<Integer, Double> gameTotals = new TreeMap<>();

        for (PlayerGameStats game : history) {

            if (!isBefore(game, season, week)) {
                continue;
            }

            int gameKey = game.getSeason() * 100 + game.getWeek();

            // Combine statistics from all players at the selected position in the same game
            gameTotals.merge(
                    gameKey,
                    statistic.applyAsDouble(game),
                    Double::sum
            );
        }

        double sum = 0;
        int count = 0;

        // Iterate from the most recent game to the oldest
        for (double total : gameTotals.descendingMap().values()) {

            if (count == n) {
                break;
            }

            sum += total;
            count++;
        }

        return count == 0 ? Double.NaN : sum / count;
    }
}
