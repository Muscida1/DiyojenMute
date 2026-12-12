package tr.com.diyojennw.mute.model;

import tr.com.diyojennw.mute.util.Text;

/**
 * Tekrar artışı kuralı (sebepler.yml > tekrar): "x2" (çarpan), "+1sa" (ekleme) veya "yok".
 *
 * @param value çarpan (MULTIPLY) ya da eklenecek süre, ms (ADD)
 */
public record RepeatRule(Kind kind, double value) {

    public enum Kind { NONE, MULTIPLY, ADD }

    public static final RepeatRule NONE = new RepeatRule(Kind.NONE, 0);

    /** "x2" / "x1,5" / "+1sa" / "yok" → kural; geçersizse null. */
    public static RepeatRule parse(String raw) {
        if (raw == null) return NONE;
        String s = Text.fold(raw).replace(" ", "");
        if (s.isEmpty() || s.equals("yok") || s.equals("0")) return NONE;
        if (s.startsWith("x") || s.startsWith("*")) {
            try {
                double factor = Double.parseDouble(s.substring(1).replace(',', '.'));
                return factor >= 1 ? new RepeatRule(Kind.MULTIPLY, factor) : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (s.startsWith("+")) {
            Long add = Text.parseDuration(s.substring(1));
            return (add != null && add > 0) ? new RepeatRule(Kind.ADD, add) : null;
        }
        return null;
    }

    /** Temel süreye "times" kadar tekrar uygular. */
    public long apply(long base, double times) {
        return switch (kind) {
            case NONE -> base;
            case MULTIPLY -> Math.round(base * Math.pow(value, times));
            case ADD -> Math.round(base + value * times);
        };
    }

    /** Listelerde gösterilen kısa yazım: "x3", "+1 saat", "yok". */
    public String describe() {
        return switch (kind) {
            case NONE -> "yok";
            case MULTIPLY -> "x" + (value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value));
            case ADD -> "+" + Text.formatDuration((long) value);
        };
    }
}
