package com.vaathavale07.data;

public class PlayerGameStats {

    // Player identification
    private final String playerId;
    private final String playerName;
    private final String position;

    // Game information
    private final int season;
    private final int week;
    private final String team;
    private final String opponent;

    // Offensive statistics
    private final int carries;
    private final int passingAttempts;
    private final int passingYards;
    private final int rushingYards;
    private final int targets;
    private final int receptions;
    private final int receivingYards;
    private final int receivingTouchdowns;

    // Advanced statistics
    private final double targetShare;
    private final int airYards;
    private final int yardsAfterCatch;

    // Fantasy scoring
    private final double fantasyPointsPPR;

    public PlayerGameStats(
            String playerId, String playerName, String position,
            int season, int week, String team, String opponent,
            int targets, int receptions, int receivingYards,
            int receivingTouchdowns, double targetShare,
            int airYards, int yardsAfterCatch, double fantasyPointsPPR) {
        this(playerId, playerName, position, season, week, team, opponent, targets,
                receptions, receivingYards, receivingTouchdowns, targetShare, airYards,
                yardsAfterCatch, fantasyPointsPPR, 0);
    }

    public PlayerGameStats(
            String playerId, String playerName, String position,
            int season, int week, String team, String opponent,
            int targets, int receptions, int receivingYards, int receivingTouchdowns,
            double targetShare, int airYards, int yardsAfterCatch, double fantasyPointsPPR, int carries) {
        this(playerId, playerName, position, season, week, team, opponent, targets,
                receptions, receivingYards, receivingTouchdowns, targetShare, airYards,
                yardsAfterCatch, fantasyPointsPPR, carries, 0, 0, 0);
    }

    public PlayerGameStats(
            String playerId, String playerName, String position,
            int season, int week, String team, String opponent,
            int targets, int receptions, int receivingYards, int receivingTouchdowns,
            double targetShare, int airYards, int yardsAfterCatch, double fantasyPointsPPR,
            int carries, int passingAttempts, int passingYards, int rushingYards) {

        this.playerId = playerId;
        this.playerName = playerName;
        this.position = position;

        this.season = season;
        this.week = week;
        this.team = team;
        this.opponent = opponent;

        this.carries = carries;
        this.passingAttempts = passingAttempts;
        this.passingYards = passingYards;
        this.rushingYards = rushingYards;
        this.targets = targets;
        this.receptions = receptions;
        this.receivingYards = receivingYards;
        this.receivingTouchdowns = receivingTouchdowns;

        this.targetShare = targetShare;
        this.airYards = airYards;
        this.yardsAfterCatch = yardsAfterCatch;

        this.fantasyPointsPPR = fantasyPointsPPR;
    }

    public String getPlayerId() {
        return playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public String getPosition() {
        return position;
    }

    public int getSeason() {
        return season;
    }

    public int getWeek() {
        return week;
    }

    public String getTeam() {
        return team;
    }

    public String getOpponent() {
        return opponent;
    }

    public int getCarries() {
        return carries;
    }

    public int getPassingAttempts() {
        return passingAttempts;
    }

    public int getPassingYards() {
        return passingYards;
    }

    public int getRushingYards() {
        return rushingYards;
    }

    public int getTargets() {
        return targets;
    }

    public int getReceptions() {
        return receptions;
    }

    public int getReceivingYards() {
        return receivingYards;
    }

    public int getReceivingTouchdowns() {
        return receivingTouchdowns;
    }

    public double getTargetShare() {
        return targetShare;
    }

    public int getAirYards() {
        return airYards;
    }

    public int getYardsAfterCatch() {
        return yardsAfterCatch;
    }

    public double getFantasyPointsPPR() {
        return fantasyPointsPPR;
    }

}
