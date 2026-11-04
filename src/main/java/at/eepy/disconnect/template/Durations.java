package at.eepy.disconnect.template;

import java.time.Duration;

/** Human-readable durations such as {@code 2d 5h 30m}. */
public final class Durations {

    private Durations() {
    }

    /**
     * Days, hours and minutes, leaving out zero parts. Below one minute (or for an
     * already passed time) the result is "less than a minute", never a negative value.
     */
    public static String format(Duration duration) {
        long minutes = duration.toMinutes();
        if (minutes < 1) {
            return "less than a minute";
        }
        long days = minutes / 1440;
        long hours = minutes % 1440 / 60;
        long rest = minutes % 60;
        StringBuilder out = new StringBuilder();
        if (days > 0) {
            out.append(days).append("d ");
        }
        if (hours > 0) {
            out.append(hours).append("h ");
        }
        if (rest > 0) {
            out.append(rest).append("m");
        }
        return out.toString().trim();
    }
}
