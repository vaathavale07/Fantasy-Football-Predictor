package com.vaathavale07.data;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

final class SpecialTeamsScores {
    private static final CSVFormat CSV = CSVFormat.DEFAULT.builder()
            .setHeader().setSkipHeaderRecord(true).get();
    private static final Map<String, String> TEAM_NAMES = Map.ofEntries(
            Map.entry("ARI", "Arizona Cardinals"), Map.entry("ATL", "Atlanta Falcons"),
            Map.entry("BAL", "Baltimore Ravens"), Map.entry("BUF", "Buffalo Bills"),
            Map.entry("CAR", "Carolina Panthers"), Map.entry("CHI", "Chicago Bears"),
            Map.entry("CIN", "Cincinnati Bengals"), Map.entry("CLE", "Cleveland Browns"),
            Map.entry("DAL", "Dallas Cowboys"), Map.entry("DEN", "Denver Broncos"),
            Map.entry("DET", "Detroit Lions"), Map.entry("GB", "Green Bay Packers"),
            Map.entry("HOU", "Houston Texans"), Map.entry("IND", "Indianapolis Colts"),
            Map.entry("JAX", "Jacksonville Jaguars"), Map.entry("KC", "Kansas City Chiefs"),
            Map.entry("LV", "Las Vegas Raiders"), Map.entry("LAC", "Los Angeles Chargers"),
            Map.entry("LA", "Los Angeles Rams"), Map.entry("LAR", "Los Angeles Rams"),
            Map.entry("MIA", "Miami Dolphins"), Map.entry("MIN", "Minnesota Vikings"),
            Map.entry("NE", "New England Patriots"), Map.entry("NO", "New Orleans Saints"),
            Map.entry("NYG", "New York Giants"), Map.entry("NYJ", "New York Jets"),
            Map.entry("PHI", "Philadelphia Eagles"), Map.entry("PIT", "Pittsburgh Steelers"),
            Map.entry("SEA", "Seattle Seahawks"), Map.entry("SF", "San Francisco 49ers"),
            Map.entry("TB", "Tampa Bay Buccaneers"), Map.entry("TEN", "Tennessee Titans"),
            Map.entry("WAS", "Washington Commanders"));

    private SpecialTeamsScores() {}

    static double kicker(CSVRecord row) {
        return count(row, "pat_made")
                + 3 * (count(row, "fg_made_0_19") + count(row, "fg_made_20_29") + count(row, "fg_made_30_39"))
                + 4 * count(row, "fg_made_40_49")
                + 5 * (count(row, "fg_made_50_59") + count(row, "fg_made_60_"));
    }

    static ArrayList<PlayerGameStats> defenseGames(Path playerStats, Path schedule, int season) throws IOException {
        Map<GameTeam, Double> events = new HashMap<>();
        try (var reader = Files.newBufferedReader(playerStats); var rows = CSV.parse(reader)) {
            for (CSVRecord row : rows) {
                if (!row.get("season_type").equals("REG")) {
                    continue;
                }
                // Sum all positions, since offensive players can return kicks and punts.
                var key = new GameTeam(row.get("game_id"), row.get("team"));
                events.merge(key, defenseEvents(row), Double::sum);
            }
        }

        var games = new ArrayList<PlayerGameStats>();
        try (var reader = Files.newBufferedReader(schedule); var rows = CSV.parse(reader)) {
            for (CSVRecord row : rows) {
                if (!row.get("game_type").equals("REG") || Integer.parseInt(row.get("season")) != season) {
                    continue;
                }
                String homeScore = row.get("home_score");
                String awayScore = row.get("away_score");
                if (missing(homeScore) || missing(awayScore)) {
                    continue;
                }
                String gameId = row.get("game_id");
                String home = row.get("home_team");
                String away = row.get("away_team");
                Double homeEvents = events.get(new GameTeam(gameId, home));
                Double awayEvents = events.get(new GameTeam(gameId, away));
                if (homeEvents == null || awayEvents == null) {
                    continue;
                }
                int week = Integer.parseInt(row.get("week"));
                games.add(teamGame(home, away, season, week, homeEvents + pointsAllowed(Integer.parseInt(awayScore))));
                games.add(teamGame(away, home, season, week, awayEvents + pointsAllowed(Integer.parseInt(homeScore))));
            }
        }
        return games;
    }

    private static double defenseEvents(CSVRecord row) {
        return count(row, "def_sacks")
                + 2 * (count(row, "def_interceptions") + count(row, "fumble_recovery_opp")
                + count(row, "def_safeties") + count(row, "def_punt_blocks")
                + count(row, "def_pat_blocks") + count(row, "def_fg_blocks"))
                + 6 * (count(row, "def_tds") + count(row, "special_teams_tds"));
    }

    private static int pointsAllowed(int points) {
        if (points == 0) return 10;
        if (points <= 6) return 7;
        if (points <= 13) return 4;
        if (points <= 20) return 1;
        if (points <= 27) return 0;
        if (points <= 34) return -1;
        return -4;
    }

    private static PlayerGameStats teamGame(String team, String opponent, int season, int week, double points) {
        String name = TEAM_NAMES.getOrDefault(team, team);
        return new PlayerGameStats("DST-" + team, name, "DST", season, week, team, opponent,
                0, 0, 0, 0, Double.NaN, 0, 0, points);
    }

    private static boolean missing(String value) {
        return value.isBlank() || value.equalsIgnoreCase("NA");
    }

    private static double count(CSVRecord row, String column) {
        String value = row.get(column);
        return missing(value) ? 0 : Double.parseDouble(value);
    }

    private record GameTeam(String gameId, String team) {}
}
