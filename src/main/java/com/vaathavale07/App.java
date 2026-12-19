package com.vaathavale07;

import com.vaathavale07.data.ScheduleLoader;

import java.io.IOException;
import java.nio.file.Path;

public class App {

    public static void main(String[] args) throws IOException {

        ScheduleLoader loader = new ScheduleLoader(
                Path.of("data/raw/schedules.csv")
        );

        String team = "CIN";
        int season = 2025;

        for (int week = 1; week <= 18; week++) {

            System.out.print("Week " + week + ": ");

            if (loader.isByeWeek(team, season, week)) {
                System.out.println("BYE");
            } else {
                System.out.println(
                        loader.getMatchup(team, season, week).get().opponent()
                );
            }
        }
    }
}