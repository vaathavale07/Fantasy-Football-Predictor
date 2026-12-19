package com.vaathavale07;

import com.vaathavale07.data.DataLoader;
import com.vaathavale07.data.PlayerGameStats;

import java.io.IOException;
import java.util.ArrayList;

public class App {

    public static void main(String[] args) throws IOException {

        ArrayList<PlayerGameStats> games = DataLoader.loadSeasons(2020, 2026);

        System.out.println("\nTotal records: " + games.size());

        // Display the first 10 records
        for (int i = 0; i < Math.min(10, games.size()); i++) {

            PlayerGameStats game = games.get(i);

            System.out.println(
                    game.getPlayerName()
                    + " | " + game.getSeason()
                    + " | Week " + game.getWeek()
                    + " | vs. " + game.getOpponent()
                    + " | " + game.getFantasyPointsPPR() + " PPR points"
            );
        }
    }
}