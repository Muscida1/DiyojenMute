package tr.com.diyojennw.mute.util;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Süre okuma/yazma ve Türkçe karakterden bağımsız anahtar karşılaştırma. (Renkler/mesajlar: config.Messages) */
public final class Text {

    /** Sınırsız süreyi temsil eder. */
    public static final long PERMANENT = -1;

    private static final long SECOND = 1000L, MINUTE = 60 * SECOND, HOUR = 60 * MINUTE, DAY = 24 * HOUR, WEEK = 7 * DAY;

    private static final long SECONDS_PER_MINUTE = MINUTE / SECOND;
    private static final long SECONDS_PER_HOUR = HOUR / SECOND;
    private static final long SECONDS_PER_DAY = DAY / SECOND;

    private static final Map<String, Long> UNITS = Map.ofEntries(
            Map.entry("sn", SECOND), Map.entry("s", SECOND), Map.entry("saniye", SECOND),
            Map.entry("dk", MINUTE), Map.entry("m", MINUTE), Map.entry("dakika", MINUTE),
            Map.entry("sa", HOUR), Map.entry("h", HOUR), Map.entry("saat", HOUR),
            Map.entry("g", DAY), Map.entry("d", DAY), Map.entry("gun", DAY),
            Map.entry("hf", WEEK), Map.entry("w", WEEK), Map.entry("hafta", WEEK));

    private static final Pattern DURATION_PART = Pattern.compile("(\\d+)([a-z]+)");

    private record DurationNames(String days, String hours, String minutes, String seconds, String permanent) {}

    private static volatile DurationNames unitNames = new DurationNames("gün", "saat", "dakika", "saniye", "Sınırsız");

    public static void configureDurationNames(String days, String hours, String minutes, String seconds, String permanent) {
        unitNames = new DurationNames(days, hours, minutes, seconds, permanent);
    }

    private Text() {}

    /** "1sa30dk" → milisaniye, "sinirsiz" → PERMANENT, geçersizse null. */
    public static Long parseDuration(String raw) {
        if (raw == null) return null;
        String s = fold(raw).replace(" ", "");
        if (s.equals("sinirsiz") || s.equals("kalici") || s.equals("-1") || s.equals("perm")) return PERMANENT;

        Matcher m = DURATION_PART.matcher(s);
        long total = 0;
        int position = 0;
        while (m.find()) {
            Long unit = UNITS.get(m.group(2));
            if (m.start() != position || unit == null) return null;
            total += Long.parseLong(m.group(1)) * unit;
            position = m.end();
        }
        return (position == s.length() && total > 0) ? total : null;
    }

    /** 9000000 → "2 saat 30 dakika" */
    public static String formatDuration(long ms) {
        DurationNames names = unitNames;
        if (ms == PERMANENT) return names.permanent();
        long seconds = Math.max(0, (ms + (SECOND - 1)) / SECOND); // yukarı yuvarla: 1sa 59dk 59.9sn kalan "2 saat" görünür
        long days = seconds / SECONDS_PER_DAY;
        long hours = seconds % SECONDS_PER_DAY / SECONDS_PER_HOUR;
        long minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE;
        long secs = seconds % SECONDS_PER_MINUTE;

        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append(' ').append(names.days()).append(' ');
        if (hours > 0) sb.append(hours).append(' ').append(names.hours()).append(' ');
        if (minutes > 0) sb.append(minutes).append(' ').append(names.minutes()).append(' ');
        if (secs > 0 && days == 0 && hours == 0) sb.append(secs).append(' ').append(names.seconds()).append(' ');
        return sb.isEmpty() ? "1 " + names.seconds() : sb.toString().trim();
    }

    /** Türkçe karakterleri sadeleştirir ve küçük harfe çevirir: "KÜFÜR" → "kufur" */
    public static String fold(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case 'ç', 'Ç' -> sb.append('c');
                case 'ğ', 'Ğ' -> sb.append('g');
                case 'ı', 'I', 'İ', 'i' -> sb.append('i');
                case 'ö', 'Ö' -> sb.append('o');
                case 'ş', 'Ş' -> sb.append('s');
                case 'ü', 'Ü' -> sb.append('u');
                default -> sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString().trim();
    }

    /** Karşılaştırma için yalnızca harf ve rakamları bırakır: "Sansürlü-Küfür" → "sansurlukufur" */
    public static String compact(String s) {
        return fold(s).replaceAll("[^a-z0-9]", "");
    }

    /** Dosyada anahtar olarak kullanılacak hale getirir: "Sansürlü Küfür" → "sansurlu-kufur" */
    public static String key(String s) {
        return fold(s).replaceAll("[\\s_]+", "-").replaceAll("[^a-z0-9-]", "");
    }
}
