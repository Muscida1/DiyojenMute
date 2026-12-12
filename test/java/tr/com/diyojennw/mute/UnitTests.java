package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.command.*;
import tr.com.diyojennw.mute.config.*;
import tr.com.diyojennw.mute.listener.*;
import tr.com.diyojennw.mute.model.*;
import tr.com.diyojennw.mute.service.*;
import tr.com.diyojennw.mute.storage.*;
import tr.com.diyojennw.mute.util.*;
import tr.com.diyojennw.mute.model.Punishment.Type;
import tr.com.diyojennw.mute.service.PenaltyCalculator.Decision;
import tr.com.diyojennw.mute.service.Punisher.Target;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static tr.com.diyojennw.mute.TestKit.*;

/** Sunucudan bağımsız birim testleri: süre/metin, tekrar kuralı, ayarlar, hesaplama, veritabanı, servis. */
final class UnitTests {

    private UnitTests() {}

    static final UUID P = UUID.randomUUID();
    static long ids = 1;

    static Settings settings(Map<String, Object> config, Map<String, Object> reasons, List<String> errors) {
        return settings(config, reasons, TestData.warns(), errors);
    }

    static Settings settings(Map<String, Object> config, Map<String, Object> reasons, Map<String, Object> warns, List<String> errors) {
        Logger log = Logger.getLogger("unit-" + System.nanoTime());
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            public void publish(LogRecord r) { if (errors != null) errors.add(r.getMessage()); }
            public void flush() {}
            public void close() {}
        });
        return Settings.load(new YamlConfiguration(config), new YamlConfiguration(reasons), new YamlConfiguration(warns), log);
    }

    static Settings defaults() {
        return settings(TestData.config(), TestData.reasons(), null);
    }

    /** Hesaplayıcıyla bir ceza verir ve geçmişe ekler (komutun yaptığının aynısı). */
    static Decision give(List<Punishment> h, Settings s, String reason, long now) {
        Reason r = s.findReason(reason);
        Decision d = PenaltyCalculator.decide(h, r, s, now);
        long end = d.warnOnly() ? now : d.permanent() ? Text.PERMANENT : now + d.duration();
        h.add(new Punishment(ids++, P, "Test", d.warnOnly() ? Type.UYARI : Type.SEBEPLI, r.key(), r.categoryKey(), r.name(), "Rehber", "", now, end, null, 0, true));
        return d;
    }

    static void run() throws Exception {
        textTests();
        ruleTests();
        settingsTests();
        calculatorTests();
        storageTests();
        serviceTests();
    }

    // =====================================================================
    static void textTests() {
        group("1. Süre ve metin işleme (Text)");
        test("'1sa30dk' = 90 dakika", () -> eq(Text.parseDuration("1sa30dk"), 90 * MIN));
        test("İngilizce kısaltmalar: 10m, 2h, 3d, 1w", () -> {
            eq(Text.parseDuration("10m"), 10 * MIN);
            eq(Text.parseDuration("2h"), 2 * HOUR);
            eq(Text.parseDuration("3d"), 3 * DAY);
            eq(Text.parseDuration("1w"), 7 * DAY);
        });
        test("Türkçe uzun yazım ve büyük harf: '1GÜN', '2 saat'", () -> {
            eq(Text.parseDuration("1GÜN"), DAY);
            eq(Text.parseDuration("2 saat"), 2 * HOUR);
        });
        test("Sınırsız yazımları: sinirsiz, Sınırsız, kalici, -1", () -> {
            for (String s : List.of("sinirsiz", "Sınırsız", "kalici", "-1")) eq(Text.parseDuration(s), Text.PERMANENT);
        });
        test("Geçersiz süreler null döner: abc, 1sa30, 0dk, 5x, boş, null", () -> {
            for (String s : Arrays.asList("abc", "1sa30", "0dk", "5x", "", null)) eq(Text.parseDuration(s), null);
        });
        test("Biçimlendirme: 2 saat 30 dakika", () -> eq(Text.formatDuration(150 * MIN), "2 saat 30 dakika"));
        test("Biçimlendirme: 1 gün 3 saat", () -> eq(Text.formatDuration(DAY + 3 * HOUR), "1 gün 3 saat"));
        test("Biçimlendirme: saniye yalnızca kısa sürelerde görünür", () -> {
            eq(Text.formatDuration(45 * SEC), "45 saniye");
            eq(Text.formatDuration(2 * MIN + 5 * SEC), "2 dakika 5 saniye");
            eq(Text.formatDuration(HOUR + 30 * SEC), "1 saat");
        });
        test("Kalan süre yukarı yuvarlanır (5sa 59dk 59.99sn → 6 saat)", () -> eq(Text.formatDuration(6 * HOUR - 10), "6 saat"));
        test("Biçimlendirme: sınırsız", () -> eq(Text.formatDuration(Text.PERMANENT), "Sınırsız"));
        test("Türkçe karakter sadeleştirme: 'ÇĞIİÖŞÜ çğıiöşü' ", () -> eq(Text.fold("ÇĞIİÖŞÜ çğıiöşü"), "cgiiosu cgiiosu"));
        test("compact / key dönüşümleri", () -> {
            eq(Text.compact("Sansürlü-Küfür"), "sansurlukufur");
            eq(Text.key("Sansürlü Küfür"), "sansurlu-kufur");
            eq(Text.key("Ses_Kaydı"), "ses-kaydi");
        });
        test("Eski renk kodu → MiniMessage: &a → <green>, bilinmeyen &z olduğu gibi kalır", () -> {
            eq(Messages.toMiniMessage("&aYeşil &zX"), "<green>Yeşil &zX");
            eq(Messages.toMiniMessage("&L kalın"), "<bold> kalın");
        });
        test("Eski HEX renk: &#FF0000 → <#ff0000>", () -> eq(Messages.toMiniMessage("&#FF0000X"), "<#ff0000>X"));
        test("Kalın sonrası renk değişince biçim sıfırlanır (eski davranış)", () ->
                eq(Messages.toMiniMessage("&c&lHata &7açıklama"), "<red><bold>Hata <reset><gray>açıklama"));
        test("Eski {yer_tutucu} → <yer_tutucu>", () -> eq(Messages.toMiniMessage("{onek}{oyuncu} - {sure}"), "<onek><oyuncu> - <sure>"));
        test("MiniMessage metnine dokunulmaz", () ->
                eq(Messages.toMiniMessage("<gradient:red:gold>Ceza</gradient> <#123456>x"), "<gradient:red:gold>Ceza</gradient> <#123456>x"));
        test("MiniMessage → düz metin", () ->
                eq(Messages.plain(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(Messages.toMiniMessage("&c&lHata &#123456x"))), "Hata x"));
    }

    // =====================================================================
    static void ruleTests() {
        group("2. Tekrar kuralı (x2, +1sa, yok)");
        test("x3: 10dk, 2 tekrar → 90dk", () -> eq(RepeatRule.parse("x3").apply(10 * MIN, 2), 90 * MIN));
        test("+1sa: 2sa, 2 tekrar → 4sa", () -> eq(RepeatRule.parse("+1sa").apply(2 * HOUR, 2), 4 * HOUR));
        test("yok / boş / 0: süre artmaz", () -> {
            for (String s : Arrays.asList("yok", "", "0", null)) eq(RepeatRule.parse(s).apply(2 * HOUR, 5), 2 * HOUR);
        });
        test("Ondalık çarpan: x1.5 ve x1,5", () -> {
            eq(RepeatRule.parse("x1.5").apply(2 * HOUR, 1), 3 * HOUR);
            eq(RepeatRule.parse("x1,5").apply(2 * HOUR, 1), 3 * HOUR);
        });
        test("Yarım tekrar: x2 ile 0.5 tekrar = √2 kat", () -> eq(RepeatRule.parse("x2").apply(100 * MIN, 0.5), Math.round(100 * MIN * Math.sqrt(2))));
        test("Geçersiz kurallar null: x0.5, xabc, +abc, abc, 2x", () -> {
            for (String s : List.of("x0.5", "xabc", "+abc", "abc", "2x")) eq(RepeatRule.parse(s), null);
        });
        test("Açıklama metinleri: x3, +1 saat, yok", () -> {
            eq(RepeatRule.parse("x3").describe(), "x3");
            eq(RepeatRule.parse("+1sa").describe(), "+1 saat");
            eq(RepeatRule.parse("yok").describe(), "yok");
            eq(RepeatRule.parse("x1.5").describe(), "x1.5");
        });
    }

    // =====================================================================
    static void settingsTests() {
        group("3. Ayar dosyalarını okuma (Settings)");
        test("Varsayılan dosyalar hatasız yüklenir", () -> {
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), TestData.reasons(), errors);
            yes(!s.hadErrors && errors.isEmpty(), "hata var: " + errors);
        });
        test("4 kategori, 13 sebep, dosyadaki sırayla", () -> {
            Settings s = defaults();
            eq(List.copyOf(s.categories.keySet()), List.of("sohbet", "saygi", "hassas", "kutsal"));
            eq(s.reasonCount(), 13);
        });
        test("Spam sebebinin tüm alanları doğru okunur", () -> {
            Reason r = defaults().findReason("spam");
            eq(r.name(), "Spam / Flood / Chat Kirletme");
            eq(r.duration(), 10 * MIN);
            eq(r.repeat().describe(), "x3");
            eq(r.max(), DAY);
            eq(r.warnFirst(), true);
            eq(r.aliases(), List.of("flood", "chat-kirletme"));
            eq(r.permission(), null);
        });
        test("Dini/Milli değerler sınırsız", () -> {
            Settings s = defaults();
            yes(s.findReason("dini-degerler").permanent() && s.findReason("milli-degerler").permanent(), "sınırsız değil");
        });
        test("Kategori ayarları: farklı sebep etkisi ve unutma süresi", () -> {
            Settings s = defaults();
            eq(s.category("sohbet").otherReasonWeight(), 0.5);
            eq(s.category("saygi").otherReasonWeight(), 1.0);
            eq(s.category("saygi").forgetAfter(), 7 * DAY);
        });
        test("Sebep adla, Türkçe karakterle, takma adla bulunur", () -> {
            Settings s = defaults();
            eq(s.findReason("Küfür").key(), "kufur");
            eq(s.findReason("HAKARET").key(), "hakaret");
            eq(s.findReason("sansurlukufur").key(), "sansurlu-kufur");
            eq(s.findReason("Irkçılık").key(), "irkcilik");
            eq(s.findReason("flood").key(), "spam");
            eq(s.findReason("din").key(), "dini-degerler");
            eq(s.findReason("olmayan"), null);
        });
        test("Genel ayarlar: engellenen komutlar, engelle modu, 30 sn işlem kilidi, sayfa boyutu", () -> {
            Settings s = defaults();
            yes(s.blockedCommands.containsAll(List.of("msg", "tell", "r", "mail")), "komut listesi eksik");
            eq(s.activeMuteMode, Settings.ActiveMuteMode.ENGELLE);
            eq(s.actionCooldown, 30 * SEC);
            eq(s.historyPageSize, 8);
            eq(s.countRemoved, true);
        });
        test("Kategoriye özel unutma süresi genel değeri ezer", () -> {
            Map<String, Object> r = TestData.reasons();
            put(r, "kategoriler.saygi.unutma-suresi", "3g");
            eq(settings(TestData.config(), r, null).category("saygi").forgetAfter(), 3 * DAY);
        });
        test("unutma-suresi: sinirsiz → hiç unutmaz (0)", () -> {
            Map<String, Object> c = TestData.config();
            put(c, "genel.unutma-suresi", "sinirsiz");
            eq(settings(c, TestData.reasons(), null).forgetAfter, 0L);
        });
        test("Hatalı süreli sebep atlanır, diğerleri çalışır, uyarı yazılır", () -> {
            Map<String, Object> r = TestData.reasons();
            put(r, "kategoriler.saygi.sebepler.hakaret.sure", "bozuk");
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), r, errors);
            eq(s.findReason("hakaret"), null);
            yes(s.findReason("kufur") != null, "küfür de kayboldu");
            yes(s.hadErrors && errors.stream().anyMatch(e -> e.contains("hakaret.sure")), "uyarı yok: " + errors);
        });
        test("Hatalı tekrar kuralı → artış kapatılır + uyarı", () -> {
            Map<String, Object> r = TestData.reasons();
            put(r, "kategoriler.saygi.sebepler.kufur.tekrar", "iki kat");
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), r, errors);
            eq(s.findReason("kufur").repeat().kind(), RepeatRule.Kind.NONE);
            yes(errors.stream().anyMatch(e -> e.contains("kufur.tekrar")), "uyarı yok");
        });
        test("Başka kategoride aynı anahtar → ikinci sebep atlanır", () -> {
            Map<String, Object> r = TestData.reasons();
            put(r, "kategoriler.hassas.sebepler.kufur", TestData.m("isim", "Kopya", "sure", "1sa"));
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), r, errors);
            eq(s.findReason("kufur").categoryKey(), "saygi");
            eq(s.reasonCount(), 13);
        });
        test("Takma ad çakışması uyarı olarak bildirilir", () -> {
            Map<String, Object> r = TestData.reasons();
            put(r, "kategoriler.saygi.sebepler.hakaret.takma-adlar", new ArrayList<>(List.of("flood")));
            List<String> errors = new ArrayList<>();
            settings(TestData.config(), r, errors);
            yes(errors.stream().anyMatch(e -> e.contains("'flood'")), "uyarı yok: " + errors);
        });
        test("'kategoriler' bölümü yoksa hata bildirilir", () -> {
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), new LinkedHashMap<>(), errors);
            eq(s.categories.size(), 0);
            yes(s.hadErrors, "hata bildirilmedi");
        });
        test("Mesaj: önek, renk ve yer tutucular", () ->
                eq(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().serialize(defaults().msg("muaf", "oyuncu", "Ali")),
                        "<dark_gray>[<red>Ceza<dark_gray>] </dark_gray></red></dark_gray><red>Ali susturulamaz."));
        test("Yer tutucu değeri MiniMessage olarak işlenmez (not içine <red> yazılsa bozulmaz)", () ->
                eq(Messages.plain(defaults().msg("muaf", "oyuncu", "<red>Ali")), "[Ceza] <red>Ali susturulamaz."));
        test("Eksik mesaj anahtarı çökmez, uyarı metni döner", () -> yes(Messages.plain(defaults().msg("yok-boyle-mesaj")).contains("eksik mesaj"), "eksik mesaj metni yok"));
        test("Çok satırlı mesaj satır satır gönderilir", () -> {
            TestPlayer p = oyuncu("Ali");
            Settings.send(p, defaults().msg("admin-yardim"));
            yes(p.messages.size() == 12, "satır sayısı: " + p.messages.size());
        });
        test("/msustur sınırları: konsol, varsayılan, moderatör, admin", () -> {
            Settings s = defaults();
            eq(s.manualLimit(new Console()), Text.PERMANENT);
            eq(s.manualLimit(oyuncu("A")), DAY);
            eq(s.manualLimit(new TestPlayer("M", "diyojenmute.msustur.limit.asistan", "diyojenmute.msustur.limit.moderator")), 7 * DAY);
            eq(s.manualLimit(new TestPlayer("Y", "diyojenmute.msustur.limit.admin", "diyojenmute.msustur.limit.asistan")), Text.PERMANENT);
        });
        test("Yeni rütbe sınırı config'den eklenebilir (kidemli-rehber: 3g)", () -> {
            Map<String, Object> c = TestData.config();
            put(c, "msustur-limitleri.kidemli-rehber", "3g");
            eq(settings(c, TestData.reasons(), null).manualLimit(new TestPlayer("K", "diyojenmute.msustur.limit.kidemli-rehber")), 3 * DAY);
        });
        test("'varsayilan' satırı yoksa sınır yok", () -> {
            Map<String, Object> c = TestData.config();
            put(c, "msustur-limitleri.varsayilan", null);
            eq(settings(c, TestData.reasons(), null).manualLimit(oyuncu("A")), Text.PERMANENT);
        });
    }

    // =====================================================================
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

    // =====================================================================
    static void storageTests() throws Exception {
        group("5. Veritabanı (gerçek SQLite)");
        File dir = Files.createTempDirectory("dm-db").toFile();
        String url = "jdbc:sqlite:" + new File(dir, "test.db").getAbsolutePath();
        Storage db = new Storage(url, null, null, false);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();

        test("Tablo oluşturulur, iki kez açmak sorun çıkarmaz", () -> { db.open(); db.open(); });
        test("Kayıt eklenince artan id döner", () -> {
            Punishment p1 = db.insert(rec(a, "hakaret", 10, 20));
            Punishment p2 = db.insert(rec(a, "kufur", 30, 40));
            yes(p1.id() > 0 && p2.id() == p1.id() + 1, "id: " + p1.id() + ", " + p2.id());
        });
        test("Oyuncunun kayıtları eklenme sırasıyla gelir", () -> {
            List<Punishment> list = db.load(a);
            eq(list.size(), 2);
            eq(list.get(0).reasonKey() + "," + list.get(1).reasonKey(), "hakaret,kufur");
        });
        test("Oyuncular birbirinin kaydını görmez", () -> {
            db.insert(rec(b, "spam", 1, 2));
            eq(db.load(b).size(), 1);
            eq(db.load(UUID.randomUUID()).size(), 0);
        });
        test("Tüm alanlar ve Türkçe karakterler korunur", () -> {
            Punishment in = new Punishment(0, a, "Çağrı", Type.MANUEL, "manuel", "", "Küfürlü şaka", "Yetkili_İsmi", "not: ğüşiöç", 5, Text.PERMANENT, null, 0, true);
            Punishment out = db.byId(db.insert(in).id()).orElseThrow();
            eq(out.withId(0), in);
        });
        test("Sınırsız (-1) bitiş korunur", () -> yes(db.load(a).stream().anyMatch(Punishment::permanent), "sınırsız kayıt yok"));
        test("Kaldırma bilgisi kaydedilir", () -> {
            long id = db.load(a).get(0).id();
            db.markRemoved(id, "Admin", 999);
            Punishment p = db.byId(id).orElseThrow();
            eq(p.removedBy() + "@" + p.removedAt(), "Admin@999");
        });
        test("Kayıt silinir, olmayan id boş döner", () -> {
            long id = db.load(b).get(0).id();
            db.delete(id);
            eq(db.byId(id), Optional.empty());
            eq(db.byId(123456), Optional.empty());
        });
        test("Kapatıp yeniden açınca veriler durur", () -> {
            db.close();
            Storage again = new Storage(url, null, null, false);
            again.open();
            eq(again.load(a).size(), 3);
            again.close();
        });
        test("Bağlantı kapandıysa kendiliğinden yeniden bağlanır", () -> {
            db.close();
            eq(db.load(a).size(), 3);
        });
    }

    static Punishment rec(UUID u, String reason, long start, long end) {
        return new Punishment(0, u, "Test", Type.SEBEPLI, reason, "saygi", reason, "Rehber", "", start, end, null, 0, true);
    }

    // =====================================================================
    static void serviceTests() throws Exception {
        group("6. Veri servisi ve önbellek (MuteService)");
        File dir = Files.createTempDirectory("dm-svc").toFile();
        Storage db = new Storage("jdbc:sqlite:" + new File(dir, "s.db").getAbsolutePath(), null, null, false);
        db.open();
        Logger quiet = Logger.getLogger("svc-test");
        quiet.setUseParentHandlers(false);
        MuteService svc = new MuteService(db, quiet);
        UUID online = UUID.randomUUID(), offline = UUID.randomUUID();
        long now = System.currentTimeMillis();

        test("İşler tek ve adı belli bir arka plan iş parçacığında çalışır", () ->
                eq(svc.run(() -> Thread.currentThread().getName()).get(), "DiyojenMute-Veritabani"));
        test("Giriş öncesi yükleme önbelleği doldurur", () -> {
            svc.run(() -> db.insert(rec(online, "hakaret", now, now + HOUR))).get();
            svc.loadOnline(online);
            yes(svc.activeMute(online, now + MIN).isPresent(), "önbellekte aktif mute yok");
        });
        test("Çevrimiçi oyuncuya eklenen ceza önbelleğe de girer", () -> {
            svc.run(() -> svc.save(rec(online, "kufur", now, now + 5 * HOUR))).get();
            eq(svc.activeMute(online, now + MIN).orElseThrow().reasonKey(), "kufur");
        });
        test("Çevrimdışı oyuncu önbelleğe alınmaz ama geçmişi okunur", () -> {
            svc.run(() -> svc.save(rec(offline, "spam", now, now + HOUR))).get();
            yes(svc.activeMute(offline, now).isEmpty(), "çevrimdışı önbelleğe girmiş");
            eq(svc.run(() -> svc.history(offline).size()).get(), 1);
        });
        test("Kaldırma önbellekte de işlenir", () -> {
            for (Punishment p : svc.run(() -> svc.history(online)).get()) svc.run(() -> { svc.markRemoved(p, "A", now); return null; }).get();
            yes(svc.activeMute(online, now + MIN).isEmpty(), "hâlâ susturulmuş");
        });
        test("Kayıt silme önbelleği günceller ve silineni döndürür", () -> {
            long id = svc.run(() -> svc.history(online).get(0).id()).get();
            Optional<Punishment> deleted = svc.run(() -> svc.deleteRecord(id)).get();
            yes(deleted.isPresent() && deleted.get().id() == id, "silinen dönmedi");
            eq(svc.run(() -> svc.history(online).size()).get(), 1);
        });
        test("Çıkışta önbellek temizlenir", () -> {
            svc.unloadOnline(online);
            svc.run(() -> svc.save(rec(online, "hakaret", now, now + HOUR))).get();
            yes(svc.activeMute(online, now).isEmpty(), "çıkıştan sonra önbellek dolu");
        });
        test("Hatalı iş future'ı hatalı tamamlar, servis çalışmaya devam eder", () -> {
            CompletableFuture<Object> f = svc.run(() -> { throw new IllegalStateException("deneme"); });
            yes(f.handle((v, e) -> e != null).get(), "hata yansımadı");
            eq(svc.run(() -> 42).get(), 42);
        });
        test("Aktif susturma = bitişi en geç olan kayıt", () -> {
            List<Punishment> h = List.of(rec(online, "a", now, now + HOUR), rec(online, "b", now + HOUR, now + 3 * HOUR), rec(online, "c", now - 3 * HOUR, now - HOUR));
            eq(MuteService.activeMute(h, now).orElseThrow().reasonKey(), "b");
        });
        test("Eşzamanlılık: 8 iş parçacığı sohbet kontrolü yaparken 300 kayıt eklenir", () -> {
            UUID u = UUID.randomUUID();
            svc.loadOnline(u);
            ExecutorService readers = Executors.newFixedThreadPool(8);
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 8; i++) futures.add(readers.submit(() -> { for (int k = 0; k < 20_000; k++) svc.activeMute(u, now); }));
            List<CompletableFuture<Punishment>> writes = new ArrayList<>();
            for (int i = 0; i < 300; i++) { int n = i; writes.add(svc.run(() -> svc.save(rec(u, "r" + n, now, now + HOUR)))); }
            for (Future<?> f : futures) f.get(30, TimeUnit.SECONDS);
            CompletableFuture.allOf(writes.toArray(new CompletableFuture[0])).get(30, TimeUnit.SECONDS);
            readers.shutdown();
            eq(svc.run(() -> svc.history(u).size()).get(), 300);
        });
        svc.shutdown();
    }
}
