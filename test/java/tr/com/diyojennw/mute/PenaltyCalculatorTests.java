package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Punishment.Type;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.service.PenaltyCalculator;
import tr.com.diyojennw.mute.service.PenaltyCalculator.Decision;
import tr.com.diyojennw.mute.util.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static tr.com.diyojennw.mute.TestKit.*;

/** Ceza süresi, tekrar ve unutma hesabı. */
final class PenaltyCalculatorTests {

    private PenaltyCalculatorTests() {}

    static final UUID P = UUID.randomUUID();
    static long ids = 1;

    static Decision give(List<Punishment> h, Settings s, String reason, long now) {
        Reason r = s.findReason(reason);
        Decision d = PenaltyCalculator.decide(h, r, s, now);
        long end = d.warnOnly() ? now : d.permanent() ? Text.PERMANENT : now + d.duration();
        h.add(new Punishment(ids++, P, "Test", d.warnOnly() ? Type.UYARI : Type.SEBEPLI, r.key(), r.categoryKey(), r.name(), "Rehber", "", now, end, null, 0, true));
        return d;
    }

    static void calculatorTests() {
        group("4. Ceza süresi hesabı (PenaltyCalculator)");
        Settings s = defaults();
        Reason hakaret = s.findReason("hakaret");

        test("Admin örneği: ilk hakaret = 2 saat", () -> eq(give(new ArrayList<>(), s, "hakaret", DAY).duration(), 2 * HOUR));
        test("1 hafta içinde 2. hakaret = 4 saat (x2)", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "hakaret", 100 * DAY);
            eq(give(h, s, "hakaret", 100 * DAY + 2 * HOUR + 3 * DAY).duration(), 4 * HOUR);
        });
        test("Küfürden sonra hakaret = 2sa + ekstra = 4 saat (Saygı kategorisi)", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "kufur", 200 * DAY);
            Decision d = give(h, s, "hakaret", 200 * DAY + 5 * HOUR);
            eq(d.duration(), 4 * HOUR);
            eq(d.sameCount() + "/" + d.otherCount(), "0/1");
        });
        test("Küfür + hakaret sonrası cinsellik = 2sa x2 x2 = 8 saat", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "kufur", 300 * DAY);
            give(h, s, "hakaret", 300 * DAY + 5 * HOUR);
            eq(give(h, s, "cinsellik", 300 * DAY + 10 * HOUR).duration(), 8 * HOUR);
        });
        test("Farklı kategori etkilemez: saygı cezaları siyaseti uzatmaz", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "kufur", 400 * DAY);
            give(h, s, "hakaret", 400 * DAY + 5 * HOUR);
            eq(give(h, s, "siyaset", 400 * DAY + 10 * HOUR).duration(), HOUR);
        });
        test("8 gün temiz → hakaret yine 2 saat", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "hakaret", 500 * DAY);
            eq(give(h, s, "hakaret", 500 * DAY + 2 * HOUR + 8 * DAY).duration(), 2 * HOUR);
        });
        test("Süre bitişten sayılır: 6.5 gün sonra hâlâ hatırlanır", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "ailevi-kufur", 600 * DAY);                 // 24 saat
            eq(give(h, s, "ailevi-kufur", 600 * DAY + DAY + 6 * DAY + 12 * HOUR).duration(), 48 * HOUR);
        });
        test("Yavaş yavaş unutma: 3 → 2 → 1 → 0 (her temiz hafta 1 ceza)", () -> {
            List<Punishment> h = new ArrayList<>();
            long t = 700 * DAY, end = 0;
            for (int i = 0; i < 3; i++) { end = t + give(h, s, "hakaret", t).duration(); t = end + HOUR; }
            var saygi = s.category("saygi");
            eq(PenaltyCalculator.remembered(h, saygi, s, end + DAY).size(), 3);
            eq(PenaltyCalculator.remembered(h, saygi, s, end + 7 * DAY + MIN).size(), 2);
            eq(PenaltyCalculator.remembered(h, saygi, s, end + 14 * DAY + MIN).size(), 1);
            eq(PenaltyCalculator.remembered(h, saygi, s, end + 21 * DAY + MIN).size(), 0);
        });
        test("Unutulan en eski ceza olur (ilk kayıt düşer)", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "kufur", 800 * DAY);
            give(h, s, "hakaret", 800 * DAY + 5 * HOUR);
            long end = h.get(1).end();
            List<Punishment> left = PenaltyCalculator.remembered(h, s.category("saygi"), s, end + 7 * DAY + MIN);
            eq(left.size(), 1);
            eq(left.get(0).reasonKey(), "hakaret");
        });
        test("Kısmi unutmadan sonra hesap: 10. günde 2sa x2² = 8 saat", () -> {
            List<Punishment> h = new ArrayList<>();
            long t = 900 * DAY, end = 0;
            for (int i = 0; i < 3; i++) { end = t + give(h, s, "hakaret", t).duration(); t = end + HOUR; }
            eq(PenaltyCalculator.decide(h, hakaret, s, end + 10 * DAY).duration(), 8 * HOUR);
        });
        test("Araya giren yeni ceza unutma sayacını sıfırlar", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "hakaret", 1000 * DAY);
            long t2 = 1000 * DAY + 2 * HOUR + 6 * DAY;             // 6. gün yeni ceza
            give(h, s, "kufur", t2);
            long end2 = h.get(1).end();
            eq(PenaltyCalculator.remembered(h, s.category("saygi"), s, end2 + 6 * DAY).size(), 2);
        });
        test("Maksimum sınır: küfür en fazla 3 gün", () -> {
            List<Punishment> h = new ArrayList<>();
            long t = 1100 * DAY;
            Decision last = null;
            for (int i = 0; i < 8; i++) { last = give(h, s, "kufur", t); t += last.duration() + HOUR; }
            eq(last.duration(), 3 * DAY);
        });
        test("Spam: uyarı → 10dk → 30dk → 90dk", () -> {
            List<Punishment> h = new ArrayList<>();
            long t = 1200 * DAY;
            eq(give(h, s, "spam", t).warnOnly(), true);
            eq(give(h, s, "spam", t += 5 * MIN).duration(), 10 * MIN);
            eq(give(h, s, "spam", t += 20 * MIN).duration(), 30 * MIN);
            eq(give(h, s, "spam", t + 40 * MIN).duration(), 90 * MIN);
        });
        test("Uyarı 7 gün sonra geçersiz olur → tekrar uyarı", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "spam", 1300 * DAY);
            eq(give(h, s, "spam", 1300 * DAY + 8 * DAY).warnOnly(), true);
        });
        test("Uyarılar tekrar sayısına eklenmez", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "tartisma", 1400 * DAY);
            Decision d = give(h, s, "tartisma", 1400 * DAY + MIN);
            eq(d.duration(), 2 * HOUR);
            eq(d.sameCount(), 0);
        });
        test("Uyarı adımı sebebe özeldir: spam cezası tartışma uyarısını atlatmaz", () -> {
            List<Punishment> h = new ArrayList<>();
            long t = 1500 * DAY;
            give(h, s, "spam", t);
            give(h, s, "spam", t + MIN);
            eq(give(h, s, "tartisma", t + 20 * MIN).warnOnly(), true);
        });
        test("Sohbet kategorisinde farklı sebep yarım sayılır: 2sa × 2^0.5 ≈ 2sa 49dk 42sn", () -> {
            List<Punishment> h = new ArrayList<>();
            long t = 1600 * DAY;
            give(h, s, "spam", t);
            give(h, s, "spam", t += MIN);
            give(h, s, "tartisma", t += 15 * MIN);
            eq(give(h, s, "tartisma", t + MIN).duration(), 10_182_000L);
        });
        test("Dini değerler = sınırsız ve süresiz aktif", () -> {
            List<Punishment> h = new ArrayList<>();
            eq(give(h, s, "dini-degerler", 1700 * DAY).permanent(), true);
            yes(h.get(0).isActiveMute(99_999 * DAY), "aktif değil");
        });
        test("Sınırsız ceza kategori hafızasından hiç düşmez", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "dini-degerler", 1800 * DAY);
            eq(PenaltyCalculator.remembered(h, s.category("kutsal"), s, 9_000 * DAY).size(), 1);
        });
        test("Kaldırılan ceza varsayılan olarak sayılır", () -> {
            List<Punishment> h = new ArrayList<>();
            give(h, s, "hakaret", 1900 * DAY);
            h.set(0, h.get(0).withRemoval("Admin", 1900 * DAY + MIN));
            yes(!h.get(0).isActiveMute(1900 * DAY + 2 * MIN), "hâlâ aktif");
            eq(PenaltyCalculator.decide(h, hakaret, s, 1900 * DAY + DAY).duration(), 4 * HOUR);
        });
        test("kaldirilan-ceza-sayilsin: false → kaldırılan sayılmaz", () -> {
            Map<String, Object> c = TestData.config();
            put(c, "genel.kaldirilan-ceza-sayilsin", false);
            Settings s2 = settings(c, TestData.reasons(), null);
            List<Punishment> h = new ArrayList<>();
            give(h, s2, "hakaret", 2000 * DAY);
            h.set(0, h.get(0).withRemoval("Admin", 2000 * DAY + MIN));
            eq(PenaltyCalculator.decide(h, s2.findReason("hakaret"), s2, 2000 * DAY + DAY).duration(), 2 * HOUR);
        });
        test("/msustur kayıtları tekrar hesabına girmez", () -> {
            List<Punishment> h = new ArrayList<>();
            h.add(new Punishment(ids++, P, "T", Type.MANUEL, "manuel", "", "x", "A", "", 2100 * DAY, 2100 * DAY + HOUR, null, 0, true));
            eq(PenaltyCalculator.decide(h, hakaret, s, 2100 * DAY + 2 * HOUR).duration(), 2 * HOUR);
        });
        test("Hiç unutmayan kategori (unutma-suresi: sinirsiz) tüm cezaları tutar", () -> {
            Map<String, Object> r = TestData.reasons();
            put(r, "kategoriler.saygi.unutma-suresi", "sinirsiz");
            Settings s2 = settings(TestData.config(), r, null);
            List<Punishment> h = new ArrayList<>();
            give(h, s2, "hakaret", 2200 * DAY);
            eq(PenaltyCalculator.remembered(h, s2.category("saygi"), s2, 9_000 * DAY).size(), 1);
        });
        test("Sonradan taşınan sebebin eski cezaları yeni kategoriye sayılır", () -> {
            List<Punishment> h = new ArrayList<>();
            h.add(new Punishment(ids++, P, "T", Type.SEBEPLI, "siyaset", "saygi", "Siyaset", "A", "", 2300 * DAY, 2300 * DAY + HOUR, null, 0, true));
            eq(PenaltyCalculator.remembered(h, s.category("hassas"), s, 2300 * DAY + 2 * HOUR).size(), 1);
            eq(PenaltyCalculator.remembered(h, s.category("saygi"), s, 2300 * DAY + 2 * HOUR).size(), 0);
        });
        test("Silinmiş sebebin kaydı eski kategorisinde sayılmaya devam eder", () -> {
            List<Punishment> h = new ArrayList<>();
            h.add(new Punishment(ids++, P, "T", Type.SEBEPLI, "eski-sebep", "saygi", "Eski", "A", "", 2400 * DAY, 2400 * DAY + HOUR, null, 0, true));
            eq(PenaltyCalculator.decide(h, hakaret, s, 2400 * DAY + 2 * HOUR).otherCount(), 1);
        });
        test("+1sa kuralıyla doğrusal artış: 2sa, 3sa, 4sa", () -> {
            Map<String, Object> r = TestData.reasons();
            put(r, "kategoriler.saygi.sebepler.hakaret.tekrar", "+1sa");
            Settings s2 = settings(TestData.config(), r, null);
            List<Punishment> h = new ArrayList<>();
            long t = 2500 * DAY;
            eq(give(h, s2, "hakaret", t).duration(), 2 * HOUR);
            eq(give(h, s2, "hakaret", t += 3 * HOUR).duration(), 3 * HOUR);
            eq(give(h, s2, "hakaret", t + 4 * HOUR).duration(), 4 * HOUR);
        });
    }
}
