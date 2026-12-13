package tr.com.diyojennw.mute.service;

import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Category;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Punishment.Type;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.util.Text;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

/**
 * Ceza süresini hesaplayan saf mantık (veritabanı veya sunucuya dokunmaz).
 *
 * <h3>Hafıza ve yavaş yavaş unutma</h3>
 * Her kategorinin ayrı bir "hafızası" vardır. Oyuncunun o kategorideki son susturması
 * bittikten sonra her "unutma-suresi" kadar temiz geçen zamanda hafızadaki EN ESKİ ceza silinir.
 * Örnek (7 gün): 3 ceza → 7 gün temiz → 2 ceza → 7 gün daha → 1 ceza → ...
 *
 * <h3>Süre</h3>
 * tekrar sayısı = hafızadaki aynı sebepli cezalar + farklı sebepli cezalar × farkli-sebep-etkisi
 * süre = tekrar kuralı(temel süre, tekrar sayısı), "maksimum" ile sınırlı.
 */
public final class PenaltyCalculator {

    /** Hesap sonucu. warnOnly ise susturma yerine uyarı verilir. */
    public record Decision(boolean warnOnly, long duration, long baseDuration, int sameCount, int otherCount) {
        public boolean permanent() { return duration == Text.PERMANENT; }
    }

    private static final long MILLIS_PER_SECOND = 1_000;

    private PenaltyCalculator() {}

    public static Decision decide(List<Punishment> history, Reason reason, Settings settings, long now) {
        return decide(history, reason, settings, now, reason.warnFirst());
    }

    /**
     * @param warnStep true ise bu sebepten geçerli bir uyarı yoksa susturmak yerine önce uyarı verilir
     *                 ("once-uyari" sebepleri ve yeni oyuncu koruması). Uyarı sınırından gelen otomatik mute'ta false.
     */
    public static Decision decide(List<Punishment> history, Reason reason, Settings settings, long now, boolean warnStep) {
        Category category = settings.category(reason.categoryKey());
        List<Punishment> memory = remembered(history, category, settings, now);

        int same = (int) memory.stream().filter(p -> p.reasonKey().equals(reason.key())).count();
        int other = memory.size() - same;

        if (warnStep && same == 0 && !hasValidWarning(history, reason, settings, category.forgetAfter(), now)) {
            return new Decision(true, reason.duration(), reason.duration(), same, other);
        }
        if (reason.permanent()) {
            return new Decision(false, Text.PERMANENT, Text.PERMANENT, same, other);
        }

        double repeats = same + other * category.otherReasonWeight();
        long duration = reason.repeat().apply(reason.duration(), repeats);
        if (reason.max() > 0) duration = Math.min(duration, reason.max());
        duration = Math.max(MILLIS_PER_SECOND, Math.round(duration / (double) MILLIS_PER_SECOND) * MILLIS_PER_SECOND); // tam saniyeye yuvarla
        return new Decision(false, duration, reason.duration(), same, other);
    }

    /** Kategori hafızasında hâlâ duran (unutulmamış) sebepli susturmalar, eskiden yeniye. */
    public static List<Punishment> remembered(List<Punishment> history, Category category, Settings settings, long now) {
        if (category == null) return List.of();
        List<Punishment> mutes = history.stream()
                .filter(p -> p.type() == Type.SEBEPLI)
                .filter(p -> settings.countRemoved() || !p.removed())
                .filter(p -> category.key().equals(settings.categoryOf(p)))
                .sorted(Comparator.comparingLong(Punishment::start).thenComparingLong(Punishment::id))
                .toList();

        Memory memory = new Memory(category.forgetAfter());
        for (Punishment p : mutes) {
            memory.forgetUntil(p.start());
            memory.add(p);
        }
        memory.forgetUntil(now);
        return List.copyOf(memory.items);
    }

    /**
     * Bu mute sebebi için geçerli bir uyarı var mı? (unutma süresi dolmamış, kaldırılmamış)
     * /sustur'un kendi uyarı adımı da, bu sebebe bağlı bir /uyar uyarısı da sayılır.
     */
    private static boolean hasValidWarning(List<Punishment> history, Reason reason, Settings settings, long forgetAfter, long now) {
        return history.stream().anyMatch(p -> p.type() == Type.UYARI && !p.removed()
                && (forgetAfter <= 0 || now - p.start() < forgetAfter)
                && (p.isWarnCommand() ? reason.key().equals(linkedMute(p, settings)) : p.reasonKey().equals(reason.key())));
    }

    private static String linkedMute(Punishment warn, Settings settings) {
        WarnReason w = settings.warnReasons().get(warn.reasonKey());
        return w == null ? null : w.muteReasonKey();
    }

    /**
     * Bu /uyar sebebinden sayılan (geçerli) uyarılar, eskiden yeniye.
     * Sayılmayanlar: kaldırılanlar, "unutma-suresi"nden eskiler ve bağlı sebepten son susturmadan öncekiler
     * (susturma sonrası sayım sıfırdan başlar).
     */
    public static List<Punishment> activeWarnings(List<Punishment> history, WarnReason warn, Settings settings, long now) {
        long lastMute = warn.muteReasonKey() == null ? Long.MIN_VALUE : history.stream()
                .filter(p -> p.type() == Type.SEBEPLI && p.reasonKey().equals(warn.muteReasonKey()))
                .mapToLong(Punishment::start).max().orElse(Long.MIN_VALUE);
        return history.stream()
                .filter(p -> p.isWarnCommand() && !p.removed() && p.reasonKey().equals(warn.key()))
                .filter(p -> settings.warnForget() <= 0 || now - p.start() < settings.warnForget())
                .filter(p -> p.start() > lastMute)
                .sorted(Comparator.comparingLong(Punishment::start).thenComparingLong(Punishment::id))
                .toList();
    }

    /** Son susturma bittikten sonra geçen her tam "window" için en eski kaydı siler. */
    private static final class Memory {
        final Deque<Punishment> items = new ArrayDeque<>();
        final long window;
        long lastEnd = Long.MIN_VALUE;
        long alreadyForgotten = 0;

        Memory(long window) { this.window = window; }

        void add(Punishment p) {
            items.addLast(p);
            if (p.effectiveEnd() > lastEnd) {
                lastEnd = p.effectiveEnd();
                alreadyForgotten = 0;
            }
        }

        void forgetUntil(long time) {
            if (items.isEmpty() || window <= 0 || time <= lastEnd) return;
            long due = (time - lastEnd) / window - alreadyForgotten;
            for (; due > 0 && !items.isEmpty(); due--) {
                items.pollFirst();
                alreadyForgotten++;
            }
        }
    }
}
