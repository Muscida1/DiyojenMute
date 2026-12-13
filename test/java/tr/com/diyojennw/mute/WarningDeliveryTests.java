package tr.com.diyojennw.mute;

import java.util.List;

import static tr.com.diyojennw.mute.TestKit.*;
import static tr.com.diyojennw.mute.WarnTests.*;

/** Çevrimdışı uyarılar, ekran ve yeni oyuncu koruması. */
final class WarningDeliveryTests {

    private WarningDeliveryTests() {}

    static void offlineAndScreenTests() throws Exception {
        group("16. Çevrimdışı uyarı ve ekran ayarları");
        test("Çevrimdışı oyuncu uyarılır, yetkiliye bilgi verilir, kayıt 'görülmedi' olur", () -> {
            fresh();
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            quit(veli);
            cmd(rehber, "uyar", "Veli", "kufur");
            contains(rehber.take(), "Oyuncu çevrimdışı, uyarıyı sunucuya girince görecek.");
            eq(warnsOf(veli).get(0).seen(), false);
        });
        test("Girişte bekleyen uyarılar gösterilir ve görüldü işaretlenir", () -> {
            fresh();
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            quit(veli);
            cmd(rehber, "uyar", "Veli", "kufur");
            veli.take();
            join(veli);
            flush();
            List<String> m = veli.take();
            contains(m, "Sen yokken 1 uyarı aldın:");
            contains(m, "» Küfür (Rehber,");
            contains(m, "Sunucumuzda küfür etmek yasaktır.");
            eq(veli.titles.size(), 1);
            eq(veli.scheduler.lastDelay, 40L);
            eq(warnsOf(veli).get(0).seen(), true);
        });
        test("Görülen uyarı sonraki girişte tekrar gösterilmez", () -> {
            fresh();
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            quit(veli);
            cmd(rehber, "uyar", "Veli", "kufur");
            join(veli);
            flush();
            quit(veli);
            veli.take();
            join(veli);
            flush();
            notContains(veli.take(), "Sen yokken");
        });
        test("Çevrimdışıyken sınır dolarsa susturulur, girişte ikisini de görür", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "1sn"), null, null);
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            quit(veli);
            cmd(rehber, "uyar", "Veli", "kufur");
            waitCooldown();
            cmd(rehber, "uyar", "Veli", "kufur");
            contains(rehber.take(), "otomatik susturuldu: 4 saat");
            veli.take();
            join(veli);
            flush();
            List<String> m = veli.take();
            contains(m, "Susturuldunuz!");
            contains(m, "Sen yokken 2 uyarı aldın:");
        });
        test("Ekran yazısı ve sesi config'den değişir, 'ses: yok' sesi kapatır", () -> {
            fresh(c -> {
                put(c, "uyari-sistemi.ekran.baslik", "&eDİKKAT");
                put(c, "uyari-sistemi.ekran.alt-baslik", "{yetkili}: {sebep} ({sayi}/{esik})");
                put(c, "uyari-sistemi.ekran.ses", "yok");
            }, null, null);
            cmd(rehber, "uyar", "Ali", "hakaret");
            eq(ali.titles, List.of("DİKKAT | Rehber: Hakaret (1/2)"));
            eq(ali.sounds, List.of());
        });
        test("/sustur'un 'önce uyarı' adımı ekranda bağlı uyarının açıklamasıyla gösterilir", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "spam");
            eq(ali.titles, List.of("⚠ UYARI ⚠ | Spam / Flood / Chat Kirletme - Aynı mesajı tekrar tekrar yazmak ve sohbeti kirletmek yasaktır."));
            contains(ali.take(), "» Aynı mesajı tekrar tekrar yazmak ve sohbeti kirletmek yasaktır.");
        });
        test("Açıklaması olmayan uyarıda alt başlık boş tireyle bitmez", () -> {
            fresh(null, null, w -> put(w, "sebepler.cinsellik", null));
            TestPlayer yeni = oyuncu("Yeni");
            yeni.playTicks = 1_000;
            join(yeni);
            cmd(rehber, "sustur", "Yeni", "cinsellik");
            eq(yeni.titles, List.of("⚠ UYARI ⚠ | Cinsellik"));
        });
        test("Girişte gösterilen /sustur uyarısı da bağlı açıklamayı kullanır", () -> {
            fresh();
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            quit(veli);
            cmd(rehber, "sustur", "Veli", "tartisma");
            join(veli);
            flush();
            contains(veli.take(), "» Tartışma (Rehber,");
            eq(veli.titles, List.of("⚠ UYARI ⚠ | Tartışma - Tartışmaları özelden veya bir yetkiliyle çözün."));
        });
    }

    static void newPlayerTests() throws Exception {
        group("17. Yeni oyuncu koruması");
        test("1 saat oynamış oyuncuya /sustur küfür → yalnızca uyarı + ekran", () -> {
            fresh();
            TestPlayer yeni = oyuncu("Yeni");
            yeni.playTicks = 72_000; // 1 saat
            join(yeni);
            cmd(rehber, "sustur", "Yeni", "kufur");
            List<String> m = rehber.take();
            contains(m, "Yeni oyuncusuna Küfür uyarısı verildi. Devam ederse 4 saat susturulacak.");
            contains(m, "Yeni oyuncu koruması: oyuncu 3 saat oynamadığı için bu sefer yalnızca uyarıldı.");
            yes(chat(yeni), "susturuldu");
            eq(yeni.titles.size(), 1);
        });
        test("Yeni oyuncu aynı sebebi tekrar ederse normal susturulur", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "yok"), null, null);
            TestPlayer yeni = oyuncu("Yeni");
            yeni.playTicks = 72_000;
            join(yeni);
            cmd(rehber, "sustur", "Yeni", "kufur");
            cmd(rehber, "sustur", "Yeni", "kufur");
            contains(rehber.take(), "Yeni susturuldu: 4 saat");
            yes(!chat(yeni), "susturulmadı");
        });
        test("3 saatten fazla oynamış oyuncu doğrudan susturulur", () -> {
            fresh();
            TestPlayer eski = oyuncu("Eski");
            eski.playTicks = 4 * 72_000; // 4 saat
            join(eski);
            cmd(rehber, "sustur", "Eski", "kufur");
            contains(rehber.take(), "Eski susturuldu: 4 saat");
        });
        test("Ağır sebeplerde (ırkçılık) koruma uygulanmaz", () -> {
            fresh();
            TestPlayer yeni = oyuncu("Yeni");
            yeni.playTicks = 1_000;
            join(yeni);
            cmd(rehber, "sustur", "Yeni", "irkcilik");
            contains(rehber.take(), "Yeni susturuldu: 1 gün");
        });
        test("Koruma kapatılırsa yeni oyuncu da doğrudan susturulur", () -> {
            fresh(c -> put(c, "uyari-sistemi.yeni-oyuncu-korumasi.acik", false), null, null);
            TestPlayer yeni = oyuncu("Yeni");
            yeni.playTicks = 1_000;
            join(yeni);
            cmd(rehber, "sustur", "Yeni", "kufur");
            contains(rehber.take(), "Yeni susturuldu: 4 saat");
        });
        test("Çevrimdışı yeni oyuncuya da uygulanır (istatistik dosyasından)", () -> {
            fresh();
            TestPlayer yeni = oyuncu("Yeni");
            yeni.playTicks = 1_000;
            join(yeni);
            quit(yeni);
            cmd(rehber, "sustur", "Yeni", "kufur");
            contains(rehber.take(), "Yeni oyuncu koruması");
        });
        test("Oynama süresi config'den değişir (10 dakika)", () -> {
            fresh(c -> put(c, "uyari-sistemi.yeni-oyuncu-korumasi.oynama-suresi", "10dk"), null, null);
            TestPlayer p = oyuncu("Orta");
            p.playTicks = 72_000; // 1 saat > 10 dk
            join(p);
            cmd(rehber, "sustur", "Orta", "kufur");
            contains(rehber.take(), "Orta susturuldu: 4 saat");
        });
    }
}
