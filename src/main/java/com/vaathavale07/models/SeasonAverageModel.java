package com.vaathavale07.models;

import com.vaathavale07.features.PlayerFeatures;

public class SeasonAverageModel implements PredictionModel {

    @Override
    public double predict(PlayerFeatures features) {

        if (features.seasonGamesPlayed() > 0) {
            return features.seasonAvgPPR();
        }

        if (features.previousSeasonGamesPlayed() > 0) {
            return features.previousSeasonAvgPPR();
        }

        return features.avgPPRLast5();
    }
}