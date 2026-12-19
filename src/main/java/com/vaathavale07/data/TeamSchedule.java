package com.vaathavale07.data;

public record TeamSchedule(
        int season,
        int week,
        String team,
        String opponent,
        boolean homeGame
) {}