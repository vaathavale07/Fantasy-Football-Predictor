package com.vaathavale07.data;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

public class DataLoader {

    public static ArrayList<PlayerGameStats> loadFile(Path filePath) throws IOException {
        return loadFile(filePath, "WR");
    }

    // Load regular-season statistics from a single CSV file
    public static ArrayList<PlayerGameStats> loadFile(Path filePath, String position)
            throws IOException {
        return loadFile(filePath, position, ScoringFormat.PPR);
    }

    private static ArrayList<PlayerGameStats> loadFile(Path filePath, String position, ScoringFormat scoring)
            throws IOException {
        ArrayList<PlayerGameStats> games = new ArrayList<>();

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .get();

        try (Reader reader = Files.newBufferedReader(filePath);
             CSVParser parser = format.parse(reader)) {

            for (CSVRecord row : parser) {

                // Use regular-season games for the selected position
                if (!row.get("position").equals(position)
                        || !row.get("season_type").equals("REG")) {
                    continue;
                }

                int receptions = Integer.parseInt(row.get("receptions"));
                PlayerGameStats game = new PlayerGameStats(
                        row.get("player_id"),
                        row.get("player_display_name"),
                        row.get("position"),
                        Integer.parseInt(row.get("season")),
                        Integer.parseInt(row.get("week")),
                        row.get("team"),
                        row.get("opponent_team"),
                        Integer.parseInt(row.get("targets")),
                        receptions,
                        Integer.parseInt(row.get("receiving_yards")),
                        Integer.parseInt(row.get("receiving_tds")),
                        parseDouble(row.get("target_share")),
                        Integer.parseInt(row.get("receiving_air_yards")),
                        Integer.parseInt(row.get("receiving_yards_after_catch")),
                        "K".equals(position) ? SpecialTeamsScores.kicker(row)
                                : scoring.points(Double.parseDouble(row.get("fantasy_points_ppr")), receptions),
                        Integer.parseInt(row.get("carries")),
                        position.equals("QB") ? Integer.parseInt(row.get("attempts")) : 0,
                        position.equals("QB") ? Integer.parseInt(row.get("passing_yards")) : 0,
                        position.equals("QB") ? Integer.parseInt(row.get("rushing_yards")) : 0
                );

                games.add(game);
            }
        }

        return games;
    }

    public static ArrayList<PlayerGameStats> loadSeasons(int startYear, int endYear) throws IOException {
        return loadSeasons(startYear, endYear, "WR");
    }

    // Load statistics across multiple seasons
    public static ArrayList<PlayerGameStats> loadSeasons(
            int startYear, int endYear, String position) throws IOException {
        return loadSeasons(startYear, endYear, position, ScoringFormat.PPR);
    }

    public static ArrayList<PlayerGameStats> loadSeasons(
            int startYear, int endYear, String position, ScoringFormat scoring) throws IOException {
        ArrayList<PlayerGameStats> allGames = new ArrayList<>();

        for (int year = startYear; year <= endYear; year++) {

            Path filePath = Path.of(
                    "data/raw/player_stats_" + year + ".csv"
            );

            ArrayList<PlayerGameStats> seasonGames = "DST".equals(position)
                    ? SpecialTeamsScores.defenseGames(filePath, Path.of("data/raw/schedules.csv"), year)
                    : loadFile(filePath, position, scoring);

            allGames.addAll(seasonGames);

            System.out.println(
                    year + ": Loaded " + seasonGames.size() + " " + position + " game records."
            );
        }

        return allGames;
    }

    // Handle missing advanced statistics
    private static double parseDouble(String value) {
        if (value.isBlank() || value.equalsIgnoreCase("NA")) {
            return Double.NaN;
        }

        return Double.parseDouble(value);
    }
}
