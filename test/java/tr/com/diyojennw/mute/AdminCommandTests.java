package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.model.Punishment;

import org.bukkit.configuration.file.YamlConfiguration;

import java.util.List;
import java.util.Map;

import static tr.com.diyojennw.mute.PluginTests.*;
import static tr.com.diyojennw.mute.TestKit.*;

/** Kategori ve susturma sebebi yönetimi. */
@SuppressWarnings("unchecked")
final class AdminCommandTests {

    private AdminCommandTests() {}

    static void adminTests() throws Exception {
        group("12. /cezasistemi (oyun içi sebep/kategori yönetimi)");
        test("Admin olmayan (asistan) kullanamaz, tab önerisi de almaz", () -> {
            fresh();
            cmd(asistan, "cezasistemi", "yenile");
            contains(asistan.take(), "yetkin yok");
            eq(tab(asistan, "cezasistemi", ""), List.of());
        });
        test("Argümansız yardım menüsü", () -> {
            fresh();
            cmd(admin, "cezasistemi");
            contains(admin.take(), "Ceza Sistemi - Admin komutları");
        });
        test("Kategori ekle → dosyaya yazılır ve anında yüklenir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "kategori", "ekle", "reklam", "Reklam", "İhlalleri");
            contains(admin.take(), "'reklam' kategorisi eklendi");
            eq(plugin.settings().category("reklam").name(), "Reklam İhlalleri");
            yes(((Map<String, Object>) reasonsFileData().get("kategoriler")).containsKey("reklam"), "dosyaya yazılmadı");
        });
        test("Aynı kategori iki kez eklenemez", () -> {
            fresh();
            cmd(admin, "cezasistemi", "kategori", "ekle", "saygi", "X");
            contains(admin.take(), "'saygi' kategorisi zaten var");
        });
        test("Geçersiz kategori anahtarı reddedilir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "kategori", "ekle", "!!!", "X");
            contains(admin.take(), "Anahtar yalnızca harf, rakam ve tire");
        });
        test("Sebep ekle → /sustur ile hemen kullanılabilir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "kategori", "ekle", "reklam", "Reklam");
            cmd(admin, "cezasistemi", "sebep", "ekle", "reklam", "sunucu-reklami", "6sa", "Sunucu", "Reklamı");
            contains(admin.take(), "'sunucu-reklami' sebebi 'reklam' kategorisine eklendi: 6 saat");
            cmd(rehber, "sustur", "Ali", "sunucu-reklami");
            contains(rehber.take(), "Ali susturuldu: 6 saat (Sunucu Reklamı)");
        });
        test("Sebep ekle: kullanılan ad/takma ad, geçersiz süre, olmayan kategori reddedilir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "sebep", "ekle", "saygi", "flood", "1sa", "X");
            contains(admin.take(), "'flood' adı zaten bir sebep veya takma ad olarak kullanılıyor");
            cmd(admin, "cezasistemi", "sebep", "ekle", "saygi", "yeni", "biraz", "X");
            contains(admin.take(), "'biraz' geçerli bir süre değil");
            cmd(admin, "cezasistemi", "sebep", "ekle", "olmayan", "yeni", "1sa", "X");
            contains(admin.take(), "'olmayan' diye bir kategori yok");
            eq(plugin.settings().reasonCount(), 13);
        });
        test("Sebep ayarla tekrar x3 → sonraki cezada uygulanır", () -> {
            fresh(STACKING, null);
            cmd(admin, "cezasistemi", "sebep", "ayarla", "hakaret", "tekrar", "x3");
            contains(admin.take(), "hakaret » tekrar = x3");
            cmd(rehber, "sustur", "Ali", "hakaret");
            cmd(rehber, "sustur", "Ali", "hakaret");
            List<Punishment> h = history(ali.getUniqueId());
            eq(h.get(1).end() - h.get(1).start(), 6 * HOUR);
        });
        test("Sebep ayarla sure (isim veya takma adla hedeflenebilir)", () -> {
            fresh();
            cmd(admin, "cezasistemi", "sebep", "ayarla", "Küfür", "sure", "5sa");
            eq(plugin.settings().findReason("kufur").duration(), 5 * HOUR);
            cmd(admin, "cezasistemi", "sebep", "ayarla", "flood", "sure", "15dk");
            eq(plugin.settings().findReason("spam").duration(), 15 * MIN);
        });
        test("Geçersiz değerler reddedilir ve dosya değişmez", () -> {
            fresh();
            int before = YamlConfiguration.saveCount;
            cmd(admin, "cezasistemi", "sebep", "ayarla", "hakaret", "tekrar", "çok");
            contains(admin.take(), "'çok' bu alan için geçerli değil");
            cmd(admin, "cezasistemi", "sebep", "ayarla", "hakaret", "sure", "uzun");
            cmd(admin, "cezasistemi", "sebep", "ayarla", "hakaret", "once-uyari", "belki");
            eq(YamlConfiguration.saveCount, before);
        });
        test("Maksimum ayarlanır ve 'yok' ile kaldırılır", () -> {
            fresh();
            cmd(admin, "cezasistemi", "sebep", "ayarla", "siyaset", "maksimum", "2sa");
            eq(plugin.settings().findReason("siyaset").max(), 2 * HOUR);
            cmd(admin, "cezasistemi", "sebep", "ayarla", "siyaset", "maksimum", "yok");
            eq(plugin.settings().findReason("siyaset").max(), 0L);
        });
        test("once-uyari evet → ilk ceza uyarıya döner", () -> {
            fresh();
            cmd(admin, "cezasistemi", "sebep", "ayarla", "siyaset", "once-uyari", "evet");
            cmd(rehber, "sustur", "Ali", "siyaset");
            contains(rehber.take(), "uyarısı verildi");
        });
        test("yetki alanı: sebep yalnızca izinli rütbeye açılır, 'yok' ile kaldırılır", () -> {
            fresh();
            cmd(admin, "cezasistemi", "sebep", "ayarla", "irkcilik", "yetki", "diyojenmute.sebep.agir");
            cmd(rehber, "sustur", "Ali", "irkcilik");
            contains(rehber.take(), "kullanmak için yetkin yok");
            cmd(admin, "cezasistemi", "sebep", "ayarla", "irkcilik", "yetki", "yok");
            cmd(rehber, "sustur", "Ali", "irkcilik");
            contains(rehber.take(), "Ali susturuldu: 1 gün");
        });
        test("Takma adlar eklenir; başka sebebin adı reddedilir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "sebep", "ayarla", "hakaret", "takma-adlar", "aşağılama,", "laf");
            eq(plugin.settings().findReason("asagilama").key(), "hakaret");
            eq(plugin.settings().findReason("laf").key(), "hakaret");
            cmd(admin, "cezasistemi", "sebep", "ayarla", "hakaret", "takma-adlar", "kufur");
            contains(admin.take(), "'kufur' bu alan için geçerli değil");
        });
        test("Sebep başka kategoriye taşınır (tüm ayarlarıyla)", () -> {
            fresh();
            cmd(admin, "cezasistemi", "sebep", "ayarla", "siyaset", "kategori", "sohbet");
            var r = plugin.settings().findReason("siyaset");
            eq(r.categoryKey() + "/" + r.duration() + "/" + r.repeat().describe() + "/" + r.max(), "sohbet/" + HOUR + "/x2/" + 7 * DAY);
            yes(plugin.settings().category("hassas").reasons().get("siyaset") == null, "eski kategoride kaldı");
        });
        test("Bilinmeyen alan adı reddedilir, geçerli alanlar listelenir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "sebep", "ayarla", "hakaret", "renk", "kırmızı");
            contains(admin.take(), "Geçersiz alan: renk. Geçerli: isim, sure, tekrar");
        });
        test("Sebep sil → artık kullanılamaz, eski kayıtlar geçmişte kalır", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "siyaset");
            cmd(admin, "cezasistemi", "sebep", "sil", "siyaset");
            contains(admin.take(), "'siyaset' sebebi silindi");
            eq(plugin.settings().findReason("siyaset"), null);
            eq(history(ali.getUniqueId()).size(), 1);
        });
        test("Dolu kategori silinemez, boş kategori silinir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "kategori", "sil", "saygi");
            contains(admin.take(), "Kategoride hâlâ sebep var");
            cmd(admin, "cezasistemi", "kategori", "ekle", "gecici", "Geçici");
            cmd(admin, "cezasistemi", "kategori", "sil", "gecici");
            contains(admin.take(), "'gecici' kategorisi silindi");
            eq(plugin.settings().category("gecici"), null);
        });
        test("Kategori ayarla farkli-sebep-etkisi 0 → küfür hakareti uzatmaz", () -> {
            fresh(STACKING, null);
            cmd(admin, "cezasistemi", "kategori", "ayarla", "saygi", "farkli-sebep-etkisi", "0");
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(rehber, "sustur", "Ali", "hakaret");
            List<Punishment> h = history(ali.getUniqueId());
            eq(h.get(1).end() - h.get(1).start(), 2 * HOUR);
        });
        test("Kategori ayarla unutma-suresi / isim; geçersiz etki reddedilir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "kategori", "ayarla", "saygi", "unutma-suresi", "3g");
            eq(plugin.settings().category("saygi").forgetAfter(), 3 * DAY);
            cmd(admin, "cezasistemi", "kategori", "ayarla", "saygi", "isim", "Saygı", "Kuralları");
            eq(plugin.settings().category("saygi").name(), "Saygı Kuralları");
            admin.take();
            cmd(admin, "cezasistemi", "kategori", "ayarla", "saygi", "farkli-sebep-etkisi", "20");
            contains(admin.take(), "'20' bu alan için geçerli değil");
        });
        test("kayitsil: hatalı ceza tamamen silinir, oyuncu konuşabilir", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "kufur");
            long id = history(ali.getUniqueId()).get(0).id();
            cmd(admin, "cezasistemi", "kayitsil", "#" + id);
            contains(admin.take(), "#" + id + " numaralı kayıt silindi (Ali)");
            yes(chat(ali), "hâlâ susturulmuş");
            eq(history(ali.getUniqueId()).size(), 0);
        });
        test("kayitsil: olmayan / geçersiz id", () -> {
            fresh();
            cmd(admin, "cezasistemi", "kayitsil", "99999");
            contains(admin.take(), "#99999 numaralı kayıt bulunamadı");
            cmd(admin, "cezasistemi", "kayitsil", "abc");
            contains(admin.take(), "Admin komutları");
        });
        test("yenile: elle düzenlenen dosya yüklenir", () -> {
            fresh();
            put(reasonsFileData(), "kategoriler.saygi.sebepler.alay", TestData.m("isim", "Alay", "sure", "30dk"));
            cmd(admin, "cezasistemi", "yenile");
            contains(admin.take(), "Ayarlar yenilendi. (4 kategori, 14 sebep, 9 uyarı sebebi)");
            eq(plugin.settings().findReason("alay").duration(), 30 * MIN);
        });
        test("yenile: hatalı satır bildirilir ama diğer sebepler çalışır", () -> {
            fresh();
            put(reasonsFileData(), "kategoriler.saygi.sebepler.hakaret.sure", "bozuk");
            cmd(admin, "cezasistemi", "yenile");
            contains(admin.take(), "Ayarlar yüklenirken sorun çıktı");
            cmd(rehber, "sustur", "Ali", "kufur");
            contains(rehber.take(), "Ali susturuldu: 4 saat");
        });
        test("Tab: alt komutlar, alanlar ve değer önerileri", () -> {
            fresh();
            eq(tab(admin, "cezasistemi", ""), List.of("yenile", "kategori", "sebep", "uyari", "kayitsil"));
            eq(tab(admin, "cezasistemi", "sebep", ""), List.of("ekle", "ayarla", "sil"));
            eq(tab(admin, "cezasistemi", "sebep", "ayarla", "hakaret", "te"), List.of("tekrar"));
            eq(tab(admin, "cezasistemi", "sebep", "ayarla", "hakaret", "tekrar", ""), List.of("x2", "x3", "+30dk", "+1sa", "yok"));
            eq(tab(admin, "cezasistemi", "kategori", "sil", "sa"), List.of("saygi"));
        });
    }
}
