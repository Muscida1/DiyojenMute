package com.diyojen.mute;

import java.util.UUID;

/**
 * Veritabanındaki tek bir ceza veya uyarı kaydı.
 *
 * @param end       bitiş zamanı (ms), sınırsız ise {@link Text#PERMANENT}, uyarıda başlangıçla aynı
 * @param removedAt erken kaldırıldıysa kaldırılma zamanı, değilse 0
 * @param seen      uyarıyı oyuncu gördü mü? (çevrimdışıyken atılan uyarı girişte gösterilir)
 */
record Punishment(long id, UUID player, String playerName, Type type,
                  String reasonKey, String categoryKey, String reasonName,
                  String staff, String note, long start, long end,
                  String removedBy, long removedAt, boolean seen) {

    /** /uyar ile atılan uyarıların kategori alanı (sebep anahtarı uyarilar.yml'deki anahtardır). */
    static final String WARN_CATEGORY = "#uyari";

    enum Type {
        SEBEPLI, // /sustur ile tanımlı sebepten (veya uyarı sınırı dolunca otomatik)
        MANUEL,  // /msustur ile elle süre verilerek
        UYARI    // /uyar ile atılan uyarı veya /sustur'un "önce uyarı" adımı
    }

    boolean permanent() {
        return end == Text.PERMANENT;
    }

    boolean removed() {
        return removedAt > 0;
    }

    /** /uyar komutuyla atılmış bir uyarı mı? (/sustur'un "önce uyarı" adımından ayırmak için) */
    boolean isWarnCommand() {
        return type == Type.UYARI && WARN_CATEGORY.equals(categoryKey);
    }

    /** Cezanın fiilen bittiği an (kaldırıldıysa kaldırılma anı). */
    long effectiveEnd() {
        if (removed()) return removedAt;
        return permanent() ? Long.MAX_VALUE : end;
    }

    boolean isActiveMute(long now) {
        return type != Type.UYARI && !removed() && (permanent() || end > now);
    }

    Punishment withId(long newId) {
        return new Punishment(newId, player, playerName, type, reasonKey, categoryKey, reasonName, staff, note, start, end, removedBy, removedAt, seen);
    }

    Punishment withRemoval(String by, long at) {
        return new Punishment(id, player, playerName, type, reasonKey, categoryKey, reasonName, staff, note, start, end, by, at, seen);
    }

    Punishment asSeen() {
        return new Punishment(id, player, playerName, type, reasonKey, categoryKey, reasonName, staff, note, start, end, removedBy, removedAt, true);
    }
}
