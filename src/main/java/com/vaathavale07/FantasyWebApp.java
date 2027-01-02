package com.vaathavale07;

import com.vaathavale07.data.ScoringFormat;
import com.vaathavale07.evaluation.EvaluationResult;
import org.apache.commons.csv.CSVFormat;

import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.StringJoiner;

final class FantasyWebApp {
    private FantasyWebApp() {}

    static void open(Map<ScoringFormat, Map<String, StartSit>> positions,
                     Map<ScoringFormat, Map<String, Map<String, EvaluationResult>>> backtests, Path playerFile, int season, int week, String slot, ScoringFormat scoring)
            throws IOException {
        var headshots = readHeadshots(playerFile);
        var weeks = new StringJoiner(",", "{", "}");
        for (int currentWeek = 1; currentWeek <= 18; currentWeek++) {
            weeks.add(json(Integer.toString(currentWeek)) + ":" + projectWeek(positions, headshots, season, currentWeek));
        }
        // Escape HTML delimiters so player data cannot terminate the JSON script element.
        String data = weeks.toString().replace("<", "\\u003c");
        String stylesheet = new String(asset("style.css"), StandardCharsets.UTF_8);
        String stadium = Base64.getEncoder().encodeToString(asset("stadium.jpg"));
        stylesheet = stylesheet.replace("/stadium.jpg", "data:image/jpeg;base64," + stadium);
        String markup = new String(asset("index.html"), StandardCharsets.UTF_8)
                .replace("<link rel=\"stylesheet\" href=\"/style.css\">", "<style>" + stylesheet + "</style>")
                .replace("<script src=\"/app.js\" defer></script>", "")
                .replace("</body>", "<script type=\"application/json\" id=\"projections\">" + data + "</script>"
                        + "<script type=\"application/json\" id=\"backtest-data\">" + backtestJson(backtests, season).replace("<", "\\u003c")
                        + "</script>"
                        + "<script type=\"application/json\" id=\"defaults\">{\"week\":" + week + ",\"slot\":" + json(slot)
                        + ",\"scoring\":" + json(scoring.id()) + "}</script><script>" + new String(asset("app.js"), StandardCharsets.UTF_8) + "</script></body>");
        Path output = Path.of("target", "fantasy-web", "index.html").toAbsolutePath();
        Files.createDirectories(output.getParent());
        Files.writeString(output, markup);
        System.out.println("Open " + output);
        if (Boolean.parseBoolean(System.getProperty("fantasy.openBrowser", "true"))
                && !GraphicsEnvironment.isHeadless() && Desktop.isDesktopSupported()
                && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            try {
                Desktop.getDesktop().browse(output.toUri());
            } catch (IOException ignored) {
                // The printed path can be opened manually.
            }
        }
    }

    private static String backtestJson(Map<ScoringFormat, Map<String, Map<String, EvaluationResult>>> reports,
                                       int season) {
        var formats = new StringJoiner(",", "{", "}");
        reports.forEach((format, byPosition) -> {
            var positions = new StringJoiner(",", "{", "}");
            byPosition.forEach((position, models) -> {
                var rows = new StringJoiner(",", "[", "]");
                models.forEach((name, result) -> {
                    var tiers = new StringJoiner(",", "[", "]");
                    for (var tier : result.tiers()) {
                        tiers.add("{\"label\":" + json(tier.projectedPprRange())
                                + ",\"mae\":" + metric(tier.mae()) + ",\"games\":" + tier.gamesEvaluated() + "}");
                    }
                    rows.add("{\"name\":" + json(name) + ",\"mae\":" + metric(result.mae())
                            + ",\"rmse\":" + metric(result.rmse()) + ",\"games\":" + result.gamesEvaluated()
                            + ",\"skipped\":" + result.gamesSkipped() + ",\"tiers\":" + tiers + "}");
                });
                positions.add(json(position) + ":" + rows);
            });
            formats.add(json(format.id()) + ":" + positions);
        });
        return "{\"season\":" + season + ",\"formats\":" + formats + "}";
    }

    private static String metric(double value) {
        return Double.isFinite(value) ? Double.toString(value) : "null";
    }

    private static byte[] asset(String file) throws IOException {
        try (var input = FantasyWebApp.class.getResourceAsStream("/web/" + file)) {
            if (input == null) {
                throw new IOException("Missing browser asset: " + file);
            }
            return input.readAllBytes();
        }
    }

    private static String projectWeek(Map<ScoringFormat, Map<String, StartSit>> positions, Map<String, String> headshots,
                                      int season, int week) {
        var players = new StringJoiner(",", "[", "]");
        for (var entry : positions.get(ScoringFormat.PPR).entrySet()) {
            for (var player : entry.getValue().playersBefore(week)) {
                var projection = entry.getValue().project(week, player);
                var scores = new StringJoiner(",", "{", "}");
                for (var format : ScoringFormat.values()) {
                    double points = format == ScoringFormat.PPR ? projection.points()
                            : positions.get(format).get(entry.getKey()).project(week, player).points();
                    scores.add(json(format.id()) + ":" + (Double.isFinite(points) ? points : "null"));
                }
                var record = new StringJoiner(",", "{", "}");
                record.add("\"id\":" + json(player.id()))
                        .add("\"name\":" + json(player.name()))
                        .add("\"team\":" + json(player.team()))
                        .add("\"position\":" + json(entry.getKey()))
                        .add("\"opponent\":" + json(projection.opponent()))
                        .add("\"headshot\":" + json(headshots.getOrDefault(player.id(), "")))
                        .add("\"scores\":" + scores);
                players.add(record.toString());
            }
        }
        return "{\"season\":" + season + ",\"week\":" + week + ",\"players\":" + players + "}";
    }

    private static Map<String, String> readHeadshots(Path file) throws IOException {
        var result = new HashMap<String, String>();
        if (Files.exists(file)) {
            var format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
            try (var reader = Files.newBufferedReader(file); var rows = format.parse(reader)) {
                for (var row : rows) {
                    if (row.isMapped("headshot") && row.get("headshot").startsWith("https://static.www.nfl.com/")) {
                        result.put(row.get("gsis_id"), row.get("headshot"));
                    }
                }
            }
        }
        return result;
    }

    private static String json(String value) {
        var output = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '"', '\\' -> output.append('\\').append(character);
                default -> {
                    if (character < 32) {
                        output.append(String.format("\\u%04x", (int) character));
                    } else {
                        output.append(character);
                    }
                }
            }
        }
        return output.append('"').toString();
    }

}
