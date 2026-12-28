package com.vaathavale07;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class PlayerSearch {

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NAME_PUNCTUATION = Pattern.compile("['’‘ʼ.]");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");

    private PlayerSearch() {}

    static List<StartSit.Player> matching(List<StartSit.Player> players, String input) {
        String query = normalize(input);
        if (query.isEmpty()) {
            return players;
        }

        return players.stream()
                .map(player -> new Match(player, score(normalize(player.name()), query)))
                .filter(match -> match.score() >= 0)
                .sorted(Comparator.comparingInt(Match::score).reversed())
                .map(Match::player)
                .toList();
    }

    static boolean exactName(String name, String input) {
        String query = compact(normalize(input));
        return !query.isEmpty() && compact(normalize(name)).equals(query);
    }

    private static int score(String name, String query) {
        String compactName = compact(name);
        String compactQuery = compact(query);
        if (compactName.equals(compactQuery)) {
            return 4;
        }
        if (compactName.startsWith(compactQuery)) {
            return 3;
        }

        String[] nameWords = name.split(" ");
        boolean wordsMatch = Arrays.stream(query.split(" "))
                .allMatch(word -> Arrays.stream(nameWords).anyMatch(part -> part.startsWith(word)));
        if (wordsMatch) {
            return 2;
        }

        return compactName.contains(compactQuery) ? 1 : -1;
    }

    private static String normalize(String text) {
        String folded = Normalizer.normalize(text, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
        String withoutMarks = MARKS.matcher(folded).replaceAll("");
        String withoutNamePunctuation = NAME_PUNCTUATION.matcher(withoutMarks).replaceAll("");
        return SEPARATORS.matcher(withoutNamePunctuation).replaceAll(" ").strip();
    }

    private static String compact(String text) {
        return text.replace(" ", "");
    }

    private record Match(StartSit.Player player, int score) {}
}
