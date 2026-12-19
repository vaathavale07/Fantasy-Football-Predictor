package com.vaathavale07.models;

import com.vaathavale07.features.PlayerFeatures;

public interface PredictionModel {

    double predict(PlayerFeatures features);
}