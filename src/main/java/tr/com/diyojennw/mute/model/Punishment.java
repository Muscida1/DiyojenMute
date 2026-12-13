package tr.com.diyojennw.mute.model;

import tr.com.diyojennw.mute.util.Text;

import java.util.UUID;

/**
 * Veritabanındaki tek bir ceza veya uyarı kaydı.
 *
 * @param end       bitiş zamanı (ms), sınırsız ise {@link Text#PERMANENT}, uyarıda başlangıçla aynı
 * @param removedAt erken kaldırıldıysa kaldırılma zamanı, değilse 0
 * @param seen      uyarıyı oyuncu gördü mü? (çevrimdışıyken atılan uyarı girişte gösterilir)
 */
public record Punishment(long id, UUID player, String playerName, Type type,
                  String reasonKey, String categoryKey, String reasonName,
                  String staff, String note, long start, long end,
                  String removedBy, long removedAt, boolean seen) {

    /** /uyar ile atılan uyarıların kategori alanı (sebep anahtarı uyarilar.yml'deki anahtardır). */
    public static final String WARN_CATEGORY = "#uyari";

    // Bu adlar veritabanındaki tur sütununa yazılır.
    public enum Type {
        SEBEPLI, // /sustur ile tanımlı sebepten (veya uyarı sınırı dolunca otomatik)
        MANUEL,  // /msustur ile elle süre verilerek
        UYARI    // /uyar ile atılan uyarı veya /sustur'un "önce uyarı" adımı
    }

    public boolean permanent() {
        return end == Text.PERMANENT;
    }

    public String remainingText(long now) {
        return Text.formatDuration(permanent() ? Text.PERMANENT : end - now);
    }

    public boolean removed() {
        return removedAt > 0;
    }

    /** /uyar komutuyla atılmış bir uyarı mı? (/sustur'un "önce uyarı" adımından ayırmak için) */
    public boolean isWarnCommand() {
        return type == Type.UYARI && WARN_CATEGORY.equals(categoryKey);
    }

    /** Cezanın fiilen bittiği an (kaldırıldıysa kaldırılma anı). */
    public long effectiveEnd() {
        if (removed()) return removedAt;
        return permanent() ? Long.MAX_VALUE : end;
    }

    public boolean isActiveMute(long now) {
        return type != Type.UYARI && !removed() && (permanent() || end > now);
    }

    public Punishment withId(long newId) {
        return new Punishment(newId, player, playerName, type, reasonKey, categoryKey, reasonName, staff, note, start, end, removedBy, removedAt, seen);
    }

    public Punishment withRemoval(String by, long at) {
        return new Punishment(id, player, playerName, type, reasonKey, categoryKey, reasonName, staff, note, start, end, by, at, seen);
    }

    public Punishment asSeen() {
        return new Punishment(id, player, playerName, type, reasonKey, categoryKey, reasonName, staff, note, start, end, removedBy, removedAt, true);
    }
}
