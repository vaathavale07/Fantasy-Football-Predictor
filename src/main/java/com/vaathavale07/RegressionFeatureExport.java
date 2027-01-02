package com.vaathavale07;

import com.vaathavale07.data.PlayerGameStats;
import com.vaathavale07.data.ScoringFormat;
import com.vaathavale07.features.FeatureExtractor;
import com.vaathavale07.models.LinearRegressionModel;
import com.vaathavale07.models.PredictionModel;

import org.apache.commons.csv.CSVFormat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

final class RegressionFeatureExport {
    private RegressionFeatureExport() {}

    static void write(Path output, List<PlayerGameStats> games, FeatureExtractor extractor,
                      int trainingStart, int trainingEnd, int holdoutSeason,
                      PredictionModel combined, PredictionModel standard, PredictionModel snaps, ScoringFormat scoring)
            throws IOException {
        var header = new ArrayList<>(List.of(
                "split", "season", "week", "player_id", "team", "opponent", "position", "actual_ppr",
                "combined_ppr", "java_standard_ppr", "java_snaps_ppr", "scoring"
        ));
        var names = LinearRegressionModel.inputNames(games.getFirst().getPosition());
        header.addAll(names.subList(1, names.size()));
        var format = CSVFormat.DEFAULT.builder().setHeader(header.toArray(String[]::new)).get();

        try (var csv = format.print(output, StandardCharsets.UTF_8)) {
            for (var game : games) {
                int season = game.getSeason();
                boolean holdout = season == holdoutSeason;
                if (!holdout && (season < trainingStart || season > trainingEnd)) {
                    continue;
                }
                var features = extractor.extractFeatures(
                        game.getPlayerId(), season, game.getWeek(), game.getOpponent()
                );
                var row = new ArrayList<Object>(List.of(
                        holdout ? "holdout" : "train", season, game.getWeek(), game.getPlayerId(),
                        game.getTeam(), game.getOpponent(), game.getPosition(), game.getFantasyPoints(),
                        holdout ? combined.predict(features) : Double.NaN,
                        holdout ? standard.predict(features) : Double.NaN,
                        holdout && snaps != null ? snaps.predict(features) : Double.NaN, scoring.id()
                ));
                double[] inputs = LinearRegressionModel.inputsFor(features, true);
                for (int i = 1; i < inputs.length; i++) {
                    row.add(inputs[i]);
                }
                csv.printRecord(row);
            }
        }
    }
}
