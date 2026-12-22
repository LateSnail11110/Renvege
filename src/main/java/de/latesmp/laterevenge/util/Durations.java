package de.latesmp.laterevenge.util;

public final class Durations {
    private Durations() {
    }

    /** Restzeit, z. B. "1h 05m", "4m 09s" oder "12s". */
    public static String format(long millis) {
        long seconds = Math.max(0, (millis + 999) / 1000);
        if (seconds >= 3600) {
            return String.format("%dh %02dm", seconds / 3600, seconds % 3600 / 60);
        }
        return seconds >= 60 ? String.format("%dm %02ds", seconds / 60, seconds % 60) : seconds + "s";
    }

    public static String ago(long millis) {
        long minutes = Math.max(0, millis) / 60_000;
        if (minutes < 1) {
            return "gerade eben";
        }
        if (minutes < 60) {
            return "vor " + minutes + " Min.";
        }
        return minutes < 1440 ? "vor " + minutes / 60 + " Std." : "vor " + minutes / 1440 + " Tag(en)";
    }
}
