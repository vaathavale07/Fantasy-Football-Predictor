package com.vaathavale07.data;

import java.util.Locale;

public enum ScoringFormat {
    STANDARD("standard", "Non-PPR", 0.0),
    HALF_PPR("half-ppr", "Half PPR", 0.5),
    PPR("ppr", "Full PPR", 1.0);

    private final String id;
    private final String label;
    private final double receptionPoints;

    ScoringFormat(String id, String label, double receptionPoints) {
        this.id = id;
        this.label = label;
        this.receptionPoints = receptionPoints;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public double points(double fullPpr, int receptions) {
        return fullPpr - (1.0 - receptionPoints) * receptions;
    }

    public static ScoringFormat parse(String value) {
        String id = value.strip().toLowerCase(Locale.ROOT);
        for (ScoringFormat format : values()) {
            if (format.id.equals(id)) {
                return format;
            }
        }
        throw new IllegalArgumentException("Choose standard, half-ppr, or ppr with -Dfantasy.scoring.");
    }
}
