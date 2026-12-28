package fr.gabinsimond.waterline.mc.moderation;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Une durée comme un modérateur l'écrit : {@code 30m}, {@code 2h}, {@code 7j} ou {@code toujours}. */
final class Duration {

    static final long FOREVER = 0;
    static final long INVALID = -1;

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;
    private static final Pattern WRITTEN = Pattern.compile("([1-9][0-9]{0,3})([mhj])");

    private Duration() {}

    /** En millisecondes, {@link #FOREVER} pour toujours, {@link #INVALID} si elle ne se lit pas. */
    static long parse(String written) {
        if (written.equals("toujours")) {
            return FOREVER;
        }
        Matcher read = WRITTEN.matcher(written);
        if (!read.matches()) {
            return INVALID;
        }
        long unit = switch (read.group(2)) {
            case "m" -> MINUTE;
            case "h" -> HOUR;
            default -> DAY;
        };
        return Long.parseLong(read.group(1)) * unit;
    }

    /** « 3 jours », « 2 heures », « 5 minutes » : arrondi vers le haut, jamais « 0 minute ». */
    static String say(long millis) {
        if (millis >= 2 * DAY) {
            return up(millis, DAY) + " jours";
        }
        if (millis >= 2 * HOUR) {
            return up(millis, HOUR) + " heures";
        }
        long minutes = Math.max(1, up(millis, MINUTE));
        return minutes + (minutes > 1 ? " minutes" : " minute");
    }

    private static long up(long millis, long unit) {
        return (millis + unit - 1) / unit;
    }
}
