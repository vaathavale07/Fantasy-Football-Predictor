package com.vaathavale07.models;

import com.vaathavale07.features.PlayerFeatures;

public class MovingAverageModel implements PredictionModel {

    @Override
    public double predict(PlayerFeatures features) {
        return features.avgPPRLast5();
    }
}