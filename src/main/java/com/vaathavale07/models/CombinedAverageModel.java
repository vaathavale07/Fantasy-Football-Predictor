package com.vaathavale07.models;

import com.vaathavale07.features.PlayerFeatures;

public class CombinedAverageModel implements PredictionModel {

    private final double movingWeight;

    private final MovingAverageModel movingModel;
    private final SeasonAverageModel seasonModel;

    public CombinedAverageModel(double movingWeight) {

        if (!Double.isFinite(movingWeight)
                || movingWeight < 0 || movingWeight > 1) {
            throw new IllegalArgumentException("Weight must be between 0 and 1");
        }

        this.movingWeight = movingWeight;

        movingModel = new MovingAverageModel();
        seasonModel = new SeasonAverageModel();
    }

    @Override
    public double predict(PlayerFeatures features) {

        double movingPrediction = movingModel.predict(features);
        double seasonPrediction = seasonModel.predict(features);

        // Handle insufficient historical data
        if (Double.isNaN(movingPrediction)) {
            return seasonPrediction;
        }

        if (Double.isNaN(seasonPrediction)) {
            return movingPrediction;
        }

        return movingWeight * movingPrediction
                + (1 - movingWeight) * seasonPrediction;
    }
}