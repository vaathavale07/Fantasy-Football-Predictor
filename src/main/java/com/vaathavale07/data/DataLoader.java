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

    // Load regular-season WR statistics from a single CSV file
    public static ArrayList<PlayerGameStats> loadFile(Path filePath)
            throws IOException {

        ArrayList<PlayerGameStats> games = new ArrayList<>();

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .get();

        try (Reader reader = Files.newBufferedReader(filePath);
             CSVParser parser = format.parse(reader)) {

            for (CSVRecord row : parser) {

                // Only include regular-season wide receivers
                if (!row.get("position").equals("WR")
                        || !row.get("season_type").equals("REG")) {
                    continue;
                }

                PlayerGameStats game = new PlayerGameStats(
                        row.get("player_id"),
                        row.get("player_display_name"),
                        row.get("position"),
                        Integer.parseInt(row.get("season")),
                        Integer.parseInt(row.get("week")),
                        row.get("team"),
                        row.get("opponent_team"),
                        Integer.parseInt(row.get("targets")),
                        Integer.parseInt(row.get("receptions")),
                        Integer.parseInt(row.get("receiving_yards")),
                        Integer.parseInt(row.get("receiving_tds")),
                        parseDouble(row.get("target_share")),
                        Integer.parseInt(row.get("receiving_air_yards")),
                        Integer.parseInt(row.get("receiving_yards_after_catch")),
                        Double.parseDouble(row.get("fantasy_points_ppr"))
                );

                games.add(game);
            }
        }

        return games;
    }

    // Load WR statistics across multiple seasons
    public static ArrayList<PlayerGameStats> loadSeasons(
            int startYear, int endYear) throws IOException {

        ArrayList<PlayerGameStats> allGames = new ArrayList<>();

        for (int year = startYear; year <= endYear; year++) {

            Path filePath = Path.of(
                    "data/raw/player_stats_" + year + ".csv"
            );

            ArrayList<PlayerGameStats> seasonGames = loadFile(filePath);

            allGames.addAll(seasonGames);

            System.out.println(
                    year + ": Loaded " + seasonGames.size() + " WR game records."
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