package com.vaathavale07.data;

import org.apache.commons.csv.CSVFormat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class OffensiveSnapHistory {

    private static final CSVFormat CSV = CSVFormat.DEFAULT.builder().setHeader().get();
    private final Map<String, List<SnapGame>> histories;

    private OffensiveSnapHistory(Map<String, List<SnapGame>> histories) {
        this.histories = histories;
    }

    public static OffensiveSnapHistory empty() {
        return new OffensiveSnapHistory(Map.of());
    }

    public static OffensiveSnapHistory load(Path directory, int firstSeason, int lastSeason)
            throws IOException {
        Map<String, String> playerIds = new HashMap<>();
        try (var reader = Files.newBufferedReader(directory.resolve("players.csv"));
             var rows = CSV.parse(reader)) {
            for (var row : rows) {
                String pfr = row.get("pfr_id");
                String gsis = row.get("gsis_id");
                if (!pfr.isBlank() && !pfr.equals("NA") && !gsis.isBlank() && !gsis.equals("NA")) {
                    String previous = playerIds.putIfAbsent(pfr, gsis);
                    if (previous != null && !previous.equals(gsis)) {
                        throw new IOException("Ambiguous PFR player ID: " + pfr);
                    }
                }
            }
        }

        Map<String, List<SnapGame>> histories = new HashMap<>();
        for (int season = firstSeason; season <= lastSeason; season++) {
            Path path = directory.resolve("snap_counts_" + season + ".csv");
            try (var reader = Files.newBufferedReader(path); var rows = CSV.parse(reader)) {
                for (var row : rows) {
                    String playerId = playerIds.get(row.get("pfr_player_id"));
                    String share = row.get("offense_pct");
                    if (playerId == null || !row.get("game_type").equals("REG")
                            || share.isBlank() || share.equals("NA")) {
                        continue;
                    }

                    double offensiveShare = Double.parseDouble(share);
                    if (!Double.isFinite(offensiveShare) || offensiveShare < 0 || offensiveShare > 1) {
                        throw new IOException("Invalid offensive snap share in " + path);
                    }

                    histories.computeIfAbsent(playerId, ignored -> new ArrayList<>()).add(
                            new SnapGame(
                                    Integer.parseInt(row.get("season")),
                                    Integer.parseInt(row.get("week")),
                                    offensiveShare
                            )
                    );
                }
            }
        }
        for (List<SnapGame> games : histories.values()) {
            games.sort(Comparator.comparingInt(SnapGame::season).thenComparingInt(SnapGame::week));
        }
        return new OffensiveSnapHistory(histories);
    }

    public double averageLastFive(String playerId, int season, int week) {
        List<SnapGame> games = histories.getOrDefault(playerId, List.of());
        double total = 0;
        int count = 0;
        for (int i = games.size() - 1; i >= 0 && count < 5; i--) {
            SnapGame game = games.get(i);
            if (game.season() < season || (game.season() == season && game.week() < week)) {
                total += game.share();
                count++;
            }
        }
        return count == 0 ? Double.NaN : total / count;
    }

    private record SnapGame(int season, int week, double share) {}
}
