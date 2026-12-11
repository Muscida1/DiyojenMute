package com.diyojen.mute;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Süre okuma/yazma, renk kodları ve Türkçe karakterden bağımsız anahtar karşılaştırma. */
final class Text {

    /** Sınırsız süreyi temsil eder. */
    static final long PERMANENT = -1;

    private static final long SECOND = 1000L, MINUTE = 60 * SECOND, HOUR = 60 * MINUTE, DAY = 24 * HOUR, WEEK = 7 * DAY;

    private static final Map<String, Long> UNITS = Map.ofEntries(
            Map.entry("sn", SECOND), Map.entry("s", SECOND), Map.entry("saniye", SECOND),
            Map.entry("dk", MINUTE), Map.entry("m", MINUTE), Map.entry("dakika", MINUTE),
            Map.entry("sa", HOUR), Map.entry("h", HOUR), Map.entry("saat", HOUR),
            Map.entry("g", DAY), Map.entry("d", DAY), Map.entry("gun", DAY),
            Map.entry("hf", WEEK), Map.entry("w", WEEK), Map.entry("hafta", WEEK));

    private static final Pattern DURATION_PART = Pattern.compile("(\\d+)([a-z]+)");
    private static final Pattern HEX_COLOR = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern COLOR_CODE = Pattern.compile("§[0-9a-fk-orx]", Pattern.CASE_INSENSITIVE);

    /** Zaman birimlerinin ekranda görünen adları (config.yml > zaman-birimleri). */
    static volatile String[] unitNames = {"gün", "saat", "dakika", "saniye", "Sınırsız"};

    private Text() {}

    /** "1sa30dk" → milisaniye, "sinirsiz" → PERMANENT, geçersizse null. */
    static Long parseDuration(String raw) {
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
    static String formatDuration(long ms) {
        String[] n = unitNames;
        if (ms == PERMANENT) return n[4];
        long seconds = Math.max(0, (ms + 999) / 1000); // yukarı yuvarla: 1sa 59dk 59.9sn kalan "2 saat" görünür
        long days = seconds / 86400, hours = seconds % 86400 / 3600, minutes = seconds % 3600 / 60, secs = seconds % 60;

        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append(' ').append(n[0]).append(' ');
        if (hours > 0) sb.append(hours).append(' ').append(n[1]).append(' ');
        if (minutes > 0) sb.append(minutes).append(' ').append(n[2]).append(' ');
        if (secs > 0 && days == 0 && hours == 0) sb.append(secs).append(' ').append(n[3]).append(' ');
        return sb.isEmpty() ? "1 " + n[3] : sb.toString().trim();
    }

    /** Türkçe karakterleri sadeleştirir ve küçük harfe çevirir: "KÜFÜR" → "kufur" */
    static String fold(String s) {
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
    static String compact(String s) {
        return fold(s).replaceAll("[^a-z0-9]", "");
    }

    /** Dosyada anahtar olarak kullanılacak hale getirir: "Sansürlü Küfür" → "sansurlu-kufur" */
    static String key(String s) {
        return fold(s).replaceAll("[\\s_]+", "-").replaceAll("[^a-z0-9-]", "");
    }

    /** &a, &#ff0000 gibi renk kodlarını çevirir. */
    static String color(String s) {
        Matcher m = HEX_COLOR.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            StringBuilder hex = new StringBuilder("§x");
            for (char c : m.group(1).toCharArray()) hex.append('§').append(c);
            m.appendReplacement(sb, Matcher.quoteReplacement(hex.toString()));
        }
        m.appendTail(sb);

        char[] chars = sb.toString().toCharArray();
        for (int i = 0; i < chars.length - 1; i++) {
            if (chars[i] == '&' && "0123456789abcdefklmnorx".indexOf(Character.toLowerCase(chars[i + 1])) >= 0) {
                chars[i] = '§';
                chars[i + 1] = Character.toLowerCase(chars[i + 1]);
            }
        }
        return new String(chars);
    }

    static String stripColor(String s) {
        return COLOR_CODE.matcher(s).replaceAll("");
    }
}
