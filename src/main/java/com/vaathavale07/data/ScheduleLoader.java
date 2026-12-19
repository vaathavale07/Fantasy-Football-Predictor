package com.vaathavale07.data;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

public class ScheduleLoader {

    private final List<TeamSchedule> schedules;

    public ScheduleLoader(Path filePath) throws IOException {

        schedules = new ArrayList<>();

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .get();

        try (Reader reader = Files.newBufferedReader(filePath);
             CSVParser parser = format.parse(reader)) {

            for (CSVRecord row : parser) {

                // Only include regular-season games
                if (!row.get("game_type").equals("REG")) {
                    continue;
                }

                int season = Integer.parseInt(row.get("season"));
                int week = Integer.parseInt(row.get("week"));

                String homeTeam = row.get("home_team");
                String awayTeam = row.get("away_team");

                // Create a schedule entry for each team
                schedules.add(new TeamSchedule(
                        season, week, homeTeam, awayTeam, true
                ));

                schedules.add(new TeamSchedule(
                        season, week, awayTeam, homeTeam, false
                ));
            }
        }
    }

    public Optional<TeamSchedule> getMatchup(
            String team, int season, int week) {

        for (TeamSchedule schedule : schedules) {
            if (schedule.team().equals(team)
                    && schedule.season() == season
                    && schedule.week() == week) {

                return Optional.of(schedule);
            }
        }

        return Optional.empty();
    }

    public boolean isByeWeek(String team, int season, int week) {

        // Verify that the team and requested week exist
        boolean validTeam = schedules.stream().anyMatch(
                s -> s.team().equals(team) && s.season() == season
        );

        boolean validWeek = schedules.stream().anyMatch(
                s -> s.season() == season && s.week() == week
        );

        if (!validTeam || !validWeek) {
            throw new IllegalArgumentException("Invalid team, season, or week");
        }

        return getMatchup(team, season, week).isEmpty();
    }
}