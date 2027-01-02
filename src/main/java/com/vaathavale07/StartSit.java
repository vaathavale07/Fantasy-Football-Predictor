package com.vaathavale07;

import com.vaathavale07.data.PlayerGameStats;
import com.vaathavale07.data.ScheduleLoader;
import com.vaathavale07.data.ScoringFormat;
import com.vaathavale07.features.FeatureExtractor;
import com.vaathavale07.models.PredictionModel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

final class StartSit {

    private final List<PlayerGameStats> games;
    private final ScheduleLoader schedule;
    private final FeatureExtractor extractor;
    private final PredictionModel model;
    private final int season;
    private final String position;
    private final ScoringFormat scoring;

    StartSit(List<PlayerGameStats> games, ScheduleLoader schedule,
             FeatureExtractor extractor, PredictionModel model, int season, String position, ScoringFormat scoring) {
        this.games = games;
        this.schedule = schedule;
        this.extractor = extractor;
        this.model = model;
        this.season = season;
        this.position = position;
        this.scoring = scoring;
    }

    List<Player> playersBefore(int week) {
        if (week < 1 || week > 18) {
            throw new IllegalArgumentException("Choose a regular-season week from 1 to 18.");
        }

        var latestGames = new HashMap<String, PlayerGameStats>();
        for (PlayerGameStats game : games) {
            if (game.getSeason() >= season - 1
                    && (game.getSeason() < season || (game.getSeason() == season && game.getWeek() < week))) {
                latestGames.merge(game.getPlayerId(), game, (previous, next) ->
                        next.getSeason() > previous.getSeason()
                                || (next.getSeason() == previous.getSeason() && next.getWeek() > previous.getWeek())
                                ? next : previous);
            }
        }

        return latestGames.values().stream()
                .map(game -> new Player(game.getPlayerId(), game.getPlayerName(), game.getTeam()))
                .sorted(Comparator.comparing(Player::name).thenComparing(Player::team).thenComparing(Player::id))
                .toList();
    }

    Player findPlayer(List<Player> available, String selection) {
        String[] fields = selection.trim().split("@", 2);
        String query = fields[0].trim();
        if (query.isEmpty()) {
            throw new IllegalArgumentException("Enter a player's name.");
        }

        var exactMatches = available.stream()
                .filter(player -> PlayerSearch.exactName(player.name(), query)
                        || ("DST".equals(position) && player.team().equalsIgnoreCase(query)))
                .toList();
        var matches = exactMatches.isEmpty() ? PlayerSearch.matching(available, query) : exactMatches;
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("No " + position + " with prior game data matches " + query + ".");
        }
        if (matches.size() > 1) {
            String suggestions = String.join(", ",
                    matches.stream().limit(5).map(Player::toString).toList());
            throw new IllegalArgumentException("Multiple players match " + query + ". Choices include "
                    + suggestions + ". Use a full name or choose a player in the desktop app.");
        }

        Player player = matches.getFirst();
        if (fields.length == 2) {
            String team = fields[1].trim().toUpperCase(Locale.ROOT);
            return new Player(player.id(), player.name(), team);
        }
        return player;
    }

    String compare(int week, List<Player> players) {
        if (players.size() < 2 || players.stream().map(Player::id).distinct().count() != players.size()) {
            throw new IllegalArgumentException("Choose at least two different players.");
        }

        List<Projection> projections = new ArrayList<>();
        for (Player player : players) {
            projections.add(project(week, player));
        }

        projections.sort(Comparator.comparingDouble(Projection::rankingPoints).reversed());
        StringBuilder output = new StringBuilder();
        output.append(String.format(Locale.ROOT, "%d Week %d %s Start/Sit (%s)%n%n", season, week, position, scoring.label()));
        output.append(String.format(Locale.ROOT, "%-26s %-13s %12s%n",
                "Player", "Opponent", "Projected points"));
        for (Projection projection : projections) {
            String points = Double.isFinite(projection.points())
                    ? String.format(Locale.ROOT, "%.2f", projection.points())
                    : "--";
            output.append(String.format(Locale.ROOT, "%-26s %-13s %12s%n",
                    projection.player(), projection.opponent(), points));
        }

        Projection best = projections.getFirst();
        double runnerUp = projections.get(1).points();
        double margin = Double.NaN;

        if (Double.isFinite(best.points()) && Double.isFinite(runnerUp)) {
            var displayedBest = new java.math.BigDecimal(
                    String.format(Locale.ROOT, "%.2f", best.points()));
            var displayedRunnerUp = new java.math.BigDecimal(
                    String.format(Locale.ROOT, "%.2f", runnerUp));
            margin = displayedBest.subtract(displayedRunnerUp).doubleValue();
        }
        if (!Double.isFinite(best.points())) {
            output.append("\nNo recommendation. None of the selected players has a projection.\n");
        } else if (!Double.isFinite(margin)) {
            output.append(String.format("%nStart %s. Only this player has a projection.%n", best.player().name()));
        } else if (Math.round(margin * 100) == 0) {
            output.append("\nNo clear pick. The top projections are essentially tied.\n");
        } else {
            output.append(String.format(Locale.ROOT, "%nStart %s by %.2f projected points.%n",
                    best.player().name(), margin));
        }

        output.append("\nTeams come from the last recorded game unless overridden. Check current injury and roster status.\n");
        return output.toString();
    }

    Projection project(int week, Player player) {
        var matchup = schedule.getMatchup(player.team(), season, week);
        if (matchup.isEmpty()) {
            try {
                String status = schedule.isByeWeek(player.team(), season, week) ? "Bye week" : "No matchup";
                return new Projection(player, status, Double.NaN);
            } catch (IllegalArgumentException error) {
                return new Projection(player, "No matchup", Double.NaN);
            }
        }

        String opponent = matchup.orElseThrow().opponent();
        double points = model.predict(extractor.extractFeatures(player.id(), season, week, opponent));
        return new Projection(player, opponent, points);
    }

    record Player(String id, String name, String team) {
        @Override
        public String toString() {
            return name + " (" + team + ")";
        }
    }

    record Projection(Player player, String opponent, double points) {
        double rankingPoints() {
            return Double.isFinite(points) ? points : Double.NEGATIVE_INFINITY;
        }
    }
}
