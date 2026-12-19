package com.vaathavale07.features;

public record PlayerFeatures(
        String playerId,
        int season,
        int week,
        String opponent,

        // Recent fantasy production
        double avgPPRLast3,
        double avgPPRLast5,
        double avgPPRLast10,

        // Recent receiving statistics
        double avgTargetsLast5,
        double avgReceptionsLast5,
        double avgReceivingYardsLast5,
        double avgReceivingTouchdownsLast5,

        // Advanced statistics
        double avgTargetShareLast5,
        double avgAirYardsLast5,
        double avgYardsAfterCatchLast5,

        // Defensive matchup statistics
        double opponentAvgPPRAllowed,
        double opponentAvgReceivingYardsAllowed,
        double opponentAvgReceptionsAllowed,
        double opponentAvgReceivingTouchdownsAllowed
) {}