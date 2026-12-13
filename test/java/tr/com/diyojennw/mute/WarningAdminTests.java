package tr.com.diyojennw.mute;

import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;

import static tr.com.diyojennw.mute.TestKit.*;
import static tr.com.diyojennw.mute.WarnTests.*;

/** Uyarı sebebi ve otomatik susturma bağlantısı yönetimi. */
@SuppressWarnings("unchecked")
final class WarningAdminTests {

    private WarningAdminTests() {}

    static void adminTests() throws Exception {
        group("18. /cezasistemi uyari (oyun içi uyarı sebebi yönetimi)");
        test("Uyarı sebebi ekle → /uyar ile hemen kullanılır, uyarilar.yml'ye yazılır", () -> {
            fresh();
            cmd(admin, "cezasistemi", "uyari", "ekle", "reklam", "yok", "Reklam", "Yapmak");
            contains(admin.take(), "'reklam' uyarı sebebi eklendi. (yalnızca uyarı)");
            yes(((Map<String, Object>) warnsFileData().get("sebepler")).containsKey("reklam"), "dosyaya yazılmadı");
            cmd(rehber, "uyar", "Ali", "reklam");
            contains(rehber.take(), "Ali uyarıldı: Reklam Yapmak (1/-)");
        });
        test("Mute sebebine bağlı yeni uyarı: 2. uyarıda o mute uygulanır", () -> {
            fastCooldown();
            cmd(admin, "cezasistemi", "uyari", "ekle", "kaba", "hakaret", "Kaba", "Konuşma");
            contains(admin.take(), "'kaba' uyarı sebebi eklendi. (2. uyarıda mute: Hakaret)");
            cmd(rehber, "uyar", "Ali", "kaba");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "kaba");
            contains(rehber.take(), "otomatik susturuldu: 2 saat (Hakaret)");
        });
        test("Ekle: olmayan mute sebebi, kullanılan ad ve geçersiz anahtar reddedilir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "uyari", "ekle", "yeni", "olmayan", "X");
            contains(admin.take(), "'olmayan' diye bir mute sebebi yok");
            cmd(admin, "cezasistemi", "uyari", "ekle", "caps", "spam", "X");
            contains(admin.take(), "'caps' adı zaten bir uyarı sebebi");
            cmd(admin, "cezasistemi", "uyari", "ekle", "!!!", "spam", "X");
            contains(admin.take(), "Anahtar yalnızca harf");
            eq(plugin.settings().warnReasons().size(), 9);
        });
        test("Ayarla mute-icin-uyari 3 → artık 3. uyarıda mute", () -> {
            fastCooldown();
            cmd(admin, "cezasistemi", "uyari", "ayarla", "kufur", "mute-icin-uyari", "3");
            contains(admin.take(), "kufur » mute-icin-uyari = 3");
            cmd(rehber, "uyar", "Ali", "kufur");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(rehber.take(), "Ali uyarıldı: Küfür (2/3)");
            eq(mutesOf(ali).size(), 0);
        });
        test("Ayarla mute-icin-uyari: geçersiz değerler (abc, 50, -1) reddedilir", () -> {
            fresh();
            for (String v : List.of("abc", "50", "-1")) {
                cmd(admin, "cezasistemi", "uyari", "ayarla", "kufur", "mute-icin-uyari", v);
                contains(admin.take(), "'" + v + "' bu alan için geçerli değil");
            }
        });
        test("Ayarla mute-sebebi: başka sebebe bağlanır, 'yok' ile bağ kaldırılır", () -> {
            fresh();
            cmd(admin, "cezasistemi", "uyari", "ayarla", "caps", "mute-sebebi", "Tartışma");
            eq(plugin.settings().findWarnReason("caps").muteReasonKey(), "tartisma");
            cmd(admin, "cezasistemi", "uyari", "ayarla", "caps", "mute-sebebi", "yok");
            eq(plugin.settings().findWarnReason("caps").mutes(), false);
        });
        test("Ayarla mesaj → sonraki uyarıda oyuncuya ve ekrana yansır", () -> {
            fresh();
            cmd(admin, "cezasistemi", "uyari", "ayarla", "hakaret", "mesaj", "Herkese", "saygı!");
            cmd(rehber, "uyar", "Ali", "hakaret");
            contains(ali.take(), "» Herkese saygı!");
            eq(ali.titles, List.of("⚠ UYARI ⚠ | Hakaret - Herkese saygı!"));
        });
        test("Ayarla takma-adlar; başka uyarının adı reddedilir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "uyari", "ayarla", "siyaset", "takma-adlar", "politika,", "parti");
            eq(plugin.settings().findWarnReason("parti").key(), "siyaset");
            cmd(admin, "cezasistemi", "uyari", "ayarla", "siyaset", "takma-adlar", "caps");
            contains(admin.take(), "'caps' bu alan için geçerli değil");
        });
        test("Ayarla isim / yetki; bilinmeyen alan reddedilir", () -> {
            fresh();
            cmd(admin, "cezasistemi", "uyari", "ayarla", "spam", "isim", "Sohbet", "Kirletme");
            eq(plugin.settings().findWarnReason("spam").name(), "Sohbet Kirletme");
            cmd(admin, "cezasistemi", "uyari", "ayarla", "spam", "yetki", "diyojenmute.uyari.ozel");
            eq(plugin.settings().findWarnReason("spam").permission(), "diyojenmute.uyari.ozel");
            admin.take();
            cmd(admin, "cezasistemi", "uyari", "ayarla", "spam", "renk", "x");
            contains(admin.take(), "Geçersiz alan: renk. Geçerli: isim, mute-sebebi, mute-icin-uyari");
        });
        test("Uyarı sebebi sil → artık kullanılamaz, eski uyarılar geçmişte kalır", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "siyaset");
            cmd(admin, "cezasistemi", "uyari", "sil", "siyaset");
            contains(admin.take(), "'siyaset' uyarı sebebi silindi");
            eq(plugin.settings().findWarnReason("siyaset"), null);
            eq(warnsOf(ali).size(), 1);
        });
        test("Bağlı mute sebebi silinirse yenilemede uyarı verilir, uyarı mute'suz çalışır", () -> {
            fresh();
            cmd(admin, "cezasistemi", "sebep", "sil", "siyaset");
            yes(JavaPlugin.LOG.stream().anyMatch(l -> l.contains("siyaset.mute-sebebi")), "uyarı yazılmadı");
            eq(plugin.settings().findWarnReason("siyaset").mutes(), false);
        });
        test("Tab: uyari alt komutları, alanlar ve mute sebepleri", () -> {
            fresh();
            eq(tab(admin, "cezasistemi", "uyari", ""), List.of("ekle", "ayarla", "sil"));
            eq(tab(admin, "cezasistemi", "uyari", "ayarla", "kufur", "mute-i"), List.of("mute-icin-uyari"));
            yes(tab(admin, "cezasistemi", "uyari", "ekle", "x", "").containsAll(List.of("kufur", "yok")), "mute sebepleri yok");
        });
    }
}
