package com.vaathavale07.features;

public record PlayerFeatures(
        String playerId,
        int season,
        int week,
        String opponent,
        String position,
        double avgCarriesLast5,
        double avgPassingAttemptsLast5,
        double avgPassingYardsLast5,
        double avgRushingYardsLast5,

        // Recent fantasy production
        double avgPPRLast3,
        double avgPPRLast5,
        double avgPPRLast10,
        double avgOffensiveSnapShareLast5,

        // Recent receiving statistics
        double avgTargetsLast5,
        double avgReceptionsLast5,
        double avgReceivingYardsLast5,
        double avgReceivingTouchdownsLast5,

        // Advanced statistics
        double avgTargetShareLast5,
        double avgAirYardsLast5,
        double avgYardsAfterCatchLast5,

        // Current season statistics
        int seasonGamesPlayed,
        double seasonAvgPPR,
        double seasonAvgTargets,
        double seasonAvgReceptions,
        double seasonAvgReceivingYards,
        double seasonAvgReceivingTouchdowns,
        double seasonAvgTargetShare,

        // Previous season statistics
        int previousSeasonGamesPlayed,
        double previousSeasonAvgPPR,

        // Defensive matchup statistics
        double opponentAvgPPRAllowed,
        double opponentAvgReceivingYardsAllowed,
        double opponentAvgReceptionsAllowed,
        double opponentAvgReceivingTouchdownsAllowed
) {}
