package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Screen;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.RepeatRule;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.util.Text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static tr.com.diyojennw.mute.TestKit.*;

/** Ayar varsayılanları, doğrulama, MiniMessage ve uyarı bağlantıları. */
final class SettingsTests {

    private SettingsTests() {}

    static void settingsTests() {
        group("3. Ayar dosyalarını okuma (Settings)");
        test("Varsayılan dosyalar hatasız yüklenir", () -> {
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), TestData.reasons(), errors);
            yes(!s.hadErrors() && errors.isEmpty(), "hata var: " + errors);
        });
        test("4 kategori, 13 sebep, dosyadaki sırayla", () -> {
            Settings s = defaults();
            eq(List.copyOf(s.categories().keySet()), List.of("sohbet", "saygi", "hassas", "kutsal"));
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
            yes(s.blockedCommands().containsAll(List.of("msg", "tell", "r", "mail")), "komut listesi eksik");
            eq(s.activeMuteMode(), Settings.ActiveMuteMode.BLOCK);
            eq(s.actionCooldown(), 30 * SEC);
            eq(s.historyPageSize(), 8);
            eq(s.countRemoved(), true);
        });
        test("Kategoriye özel unutma süresi genel değeri ezer", () -> {
            Map<String, Object> r = TestData.reasons();
            put(r, "kategoriler.saygi.unutma-suresi", "3g");
            eq(settings(TestData.config(), r, null).category("saygi").forgetAfter(), 3 * DAY);
        });
        test("unutma-suresi: sinirsiz → hiç unutmaz (0)", () -> {
            Map<String, Object> c = TestData.config();
            put(c, "genel.unutma-suresi", "sinirsiz");
            eq(settings(c, TestData.reasons(), null).forgetAfter(), 0L);
        });
        test("Hatalı süreli sebep atlanır, diğerleri çalışır, uyarı yazılır", () -> {
            Map<String, Object> r = TestData.reasons();
            put(r, "kategoriler.saygi.sebepler.hakaret.sure", "bozuk");
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), r, errors);
            eq(s.findReason("hakaret"), null);
            yes(s.findReason("kufur") != null, "küfür de kayboldu");
            yes(s.hadErrors() && errors.stream().anyMatch(e -> e.contains("hakaret.sure")), "uyarı yok: " + errors);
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
            eq(s.categories().size(), 0);
            yes(s.hadErrors(), "hata bildirilmedi");
        });
        test("Mesaj: önek, renk ve yer tutucular", () ->
                eq(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().serialize(defaults().msg("muaf", "oyuncu", "Ali")),
                        "<dark_gray>[<red>Ceza<dark_gray>] </dark_gray></red></dark_gray><red>Ali susturulamaz."));
        test("Yer tutucu değeri MiniMessage olarak işlenmez (not içine <red> yazılsa bozulmaz)", () ->
                eq(Messages.plain(defaults().msg("muaf", "oyuncu", "<red>Ali")), "[Ceza] <red>Ali susturulamaz."));
        test("Eksik mesaj anahtarı çökmez, uyarı metni döner", () -> yes(Messages.plain(defaults().msg("yok-boyle-mesaj")).contains("eksik mesaj"), "eksik mesaj metni yok"));
        test("Çok satırlı mesaj satır satır gönderilir", () -> {
            TestPlayer p = oyuncu("Ali");
            Messages.send(p, defaults().msg("admin-yardim"));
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

    static void warningSettingsTests() {
        group("13. Uyarı ayarları (uyarilar.yml + config.yml)");
        test("9 uyarı sebebi hatasız yüklenir, bağlı mute sebepleri doğru", () -> {
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), TestData.reasons(), errors);
            yes(errors.isEmpty(), "hata: " + errors);
            eq(s.warnReasons().size(), 9);
            WarnReason caps = s.findWarnReason("caps");
            eq(caps.key() + "→" + caps.muteReasonKey() + "@" + caps.threshold(), "buyuk-harf→spam@3");
            eq(s.findWarnReason("Küfür").message(), "Sunucumuzda küfür etmek yasaktır.");
        });
        test("Genel uyarı ayarları: bekleme 30sn, unutma 7g, yeni oyuncu 3sa + 5 hariç sebep", () -> {
            Settings s = defaults();
            eq(s.actionCooldown(), 30 * SEC);
            eq(s.warnForget(), 7 * DAY);
            eq(s.newPlayerProtection(), true);
            eq(s.newPlayerPlaytime(), 3 * HOUR);
            eq(s.newPlayerExcluded(), Set.of("dini-degerler", "milli-degerler", "irkcilik", "cinsel-kimlik", "ailevi-kufur"));
        });
        test("Ekran ayarları saniyeden tick'e çevrilir", () -> {
            Screen sc = defaults().warnScreen();
            eq(sc.fadeIn() + "/" + sc.stay() + "/" + sc.fadeOut(), "10/100/20");
            eq(sc.sound(), "minecraft:entity.villager.no");
        });
        test("Olmayan mute sebebine bağlı uyarı: hata bildirilir, otomatik mute kapanır", () -> {
            Map<String, Object> w = TestData.warns();
            put(w, "sebepler.kufur.mute-sebebi", "olmayan");
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), TestData.reasons(), w, errors);
            yes(errors.stream().anyMatch(e -> e.contains("kufur.mute-sebebi")), "hata yok: " + errors);
            eq(s.findWarnReason("kufur").mutes(), false);
        });
        test("mute-sebebi: yok → yalnızca uyarı; mute-icin-uyari: 0 → hiç mute", () -> {
            Map<String, Object> w = TestData.warns();
            put(w, "sebepler.kufur.mute-sebebi", "yok");
            put(w, "sebepler.hakaret.mute-icin-uyari", 0);
            Settings s = settings(TestData.config(), TestData.reasons(), w, null);
            eq(s.findWarnReason("kufur").mutes(), false);
            eq(s.findWarnReason("hakaret").mutes(), false);
        });
        test("Uyarı takma adı çakışması bildirilir", () -> {
            Map<String, Object> w = TestData.warns();
            put(w, "sebepler.hakaret.takma-adlar", new ArrayList<>(List.of("caps")));
            List<String> errors = new ArrayList<>();
            settings(TestData.config(), TestData.reasons(), w, errors);
            yes(errors.stream().anyMatch(e -> e.contains("'caps'")), "hata yok");
        });
        test("uyarilar.yml yoksa /uyar sebepsiz kalır ama eklenti çalışır", () -> {
            List<String> errors = new ArrayList<>();
            Settings s = settings(TestData.config(), TestData.reasons(), new LinkedHashMap<>(), errors);
            eq(s.warnReasons().size(), 0);
            eq(s.reasonCount(), 13);
        });
    }
}
