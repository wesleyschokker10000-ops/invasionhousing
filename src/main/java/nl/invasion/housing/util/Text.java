package nl.invasion.housing.util;

import net.kyori.adventure.text.minimessage.MiniMessage;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class Text {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm").withZone(ZoneId.systemDefault());

    private Text() { }

    public static String date(long millis) {
        return DATE.format(Instant.ofEpochMilli(millis));
    }

    /** "3d 4u", "5u 12m", "40m". */
    public static String duration(long millis) {
        if (millis <= 0) return "0m";
        long minutes = millis / 60_000L;
        long days = minutes / 1440;
        long hours = (minutes % 1440) / 60;
        long mins = minutes % 60;
        if (days > 0) return days + "d " + hours + "u";
        if (hours > 0) return hours + "u " + mins + "m";
        return Math.max(1, mins) + "m";
    }

    public static String escape(String s) {
        return MiniMessage.miniMessage().escapeTags(s == null ? "" : s);
    }

    /** Strips MiniMessage tags and legacy colour codes from player input. */
    public static String clean(String s) {
        String noTags = MiniMessage.miniMessage().stripTags(s);
        return noTags.replaceAll("[&§][0-9a-fk-orA-FK-OR]", "").trim();
    }
}
