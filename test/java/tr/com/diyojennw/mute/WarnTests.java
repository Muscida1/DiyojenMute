package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Punishment.Type;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static tr.com.diyojennw.mute.TestKit.*;

/** Uyarı sistemi (/uyar) testleri: ayarlar, sayım, ekran, bekleme, otomatik mute, çevrimdışı, yeni oyuncu, admin. */
@SuppressWarnings("unchecked")
final class WarnTests {

    private WarnTests() {}

    static TestPlayer ali, rehber, rehber2, asistan, admin;

    static void fresh(Consumer<Map<String, Object>> config, Consumer<Map<String, Object>> reasons, Consumer<Map<String, Object>> warns) throws Exception {
        start(config, reasons, warns);
        ali = oyuncu("Ali");
        rehber = TestKit.rehber("Rehber");
        rehber2 = TestKit.rehber("Rehber2");
        asistan = TestKit.asistan("Asistan");
        admin = TestKit.admin("Admin");
        joinAndClear(ali, rehber, rehber2, asistan, admin);
    }

    static void fresh() throws Exception {
        fresh(null, null, null);
    }

    /** Bekleme süresini 1 saniyeye indirir (art arda uyarı senaryoları için). */
    static void fastCooldown() throws Exception {
        fresh(c -> put(c, "genel.islem-bekleme-suresi", "1sn"), null, null);
    }

    static void waitCooldown() throws InterruptedException {
        Thread.sleep(1100);
    }

    static List<Punishment> warnsOf(TestPlayer p) throws Exception {
        return history(p.getUniqueId()).stream().filter(Punishment::isWarnCommand).toList();
    }

    static List<Punishment> mutesOf(TestPlayer p) throws Exception {
        return history(p.getUniqueId()).stream().filter(x -> x.type() == Type.SEBEPLI).toList();
    }

    static void run() throws Exception {
        SettingsTests.warningSettingsTests();
        commandTests();
        countingTests();
        WarningDeliveryTests.offlineAndScreenTests();
        WarningDeliveryTests.newPlayerTests();
        WarningAdminTests.adminTests();
        StorageTests.migrationTests();
        if (plugin != null) plugin.onDisable();
    }

    // =====================================================================
    static void commandTests() throws Exception {
        group("14. /uyar komutu, ekran ve bekleme süresi");
        test("İzni olmayan oyuncu /uyar kullanamaz", () -> {
            fresh();
            cmd(ali, "uyar", "Rehber", "kufur");
            contains(ali.take(), "yetkin yok");
        });
        test("Argümansız: kullanım + uyarı sebepleri listesi", () -> {
            fresh();
            cmd(rehber, "uyar");
            List<String> m = rehber.take();
            contains(m, "Kullanım: /uyar <oyuncu> <sebep>");
            contains(m, "kufur » Küfür (2. uyarıda mute: Küfür)");
            contains(m, "buyuk-harf » Büyük Harf Kullanımı (3. uyarıda mute: Spam / Flood / Chat Kirletme)");
        });
        test("Bilinmeyen uyarı sebebi", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "xyz");
            contains(rehber.take(), "'xyz' diye bir uyarı sebebi yok");
        });
        test("İlk uyarı: yetkiliye 1/2, oyuncuya açıklama ve sonraki mute süresi", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "küfür");
            contains(rehber.take(), "Ali uyarıldı: Küfür (1/2)");
            List<String> m = ali.take();
            contains(m, "Rehber seni uyardı: Küfür (1/2)");
            contains(m, "» Sunucumuzda küfür etmek yasaktır.");
            contains(m, "Bu sebepten bir kez daha uyarılırsan 4 saat susturulacaksın.");
        });
        test("Uyarı oyuncunun ekranında başlık + ses olarak çıkar", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "kufur");
            eq(ali.titles, List.of("⚠ UYARI ⚠ | Küfür - Sunucumuzda küfür etmek yasaktır."));
            eq(ali.sounds, List.of("minecraft:entity.villager.no"));
        });
        test("Ekran Folia uyumlu şekilde oyuncunun zamanlayıcısıyla gönderilir", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "kufur");
            eq(ali.scheduler.runs, 1);
        });
        test("Uyarılan oyuncu susturulmaz, konuşmaya devam eder", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "kufur");
            yes(chat(ali), "susturuldu");
            eq(warnsOf(ali).size(), 1);
        });
        test("Yetkililere bildirim gider (bildirim izni olanlar)", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "hakaret");
            contains(asistan.take(), "[Uyarı] Rehber » Ali | Hakaret (1/2)");
            notContains(rehber.take(), "[Uyarı] Rehber");
        });
        test("30 saniye işlem kilidi: başka rehber aynı oyuncuyu uyaramaz", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "kufur");
            cmd(rehber2, "uyar", "Ali", "hakaret");
            contains(rehber2.take(), "Ali 0 saniye önce Rehber tarafından işlem gördü, ikinci işlem uygulanmadı. (30 sn sonra tekrar işlem yapılabilir)");
            eq(warnsOf(ali).size(), 1);
        });
        test("Bekleme oyuncuya özeldir: başka oyuncu hemen uyarılabilir", () -> {
            fresh();
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            cmd(rehber, "uyar", "Ali", "kufur");
            cmd(rehber, "uyar", "Veli", "kufur");
            eq(warnsOf(veli).size(), 1);
        });
        test("Bekleme süresi dolunca tekrar uyarılabilir", () -> {
            fastCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            waitCooldown();
            cmd(rehber2, "uyar", "Ali", "hakaret");
            eq(warnsOf(ali).size(), 2);
        });
        test("Aynı anda 10 yetkili uyarırsa yalnızca biri geçer", () -> {
            fresh();
            ExecutorService pool = Executors.newFixedThreadPool(10);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                TestPlayer staff = TestKit.rehber("R" + i);
                fs.add(pool.submit(() -> {
                    go.await();
                    var pc = plugin.getCommand("uyar");
                    pc.executor.onCommand(staff, pc, "uyar", new String[]{"Ali", "kufur"});
                    return null;
                }));
            }
            go.countDown();
            for (Future<?> f : fs) f.get(10, TimeUnit.SECONDS);
            pool.shutdown();
            flush();
            eq(warnsOf(ali).size(), 1);
        });
        test("Muaf yetkili uyarılamaz", () -> {
            fresh();
            cmd(rehber, "uyar", "Admin", "kufur");
            contains(rehber.take(), "Admin susturulamaz");
        });
        test("Özel yetkili uyarı sebebi: izni olmayan kullanamaz ve listede görmez", () -> {
            fresh(null, null, w -> put(w, "sebepler.siyaset.yetki", "diyojenmute.uyari.siyaset"));
            cmd(rehber, "uyar", "Ali", "siyaset");
            contains(rehber.take(), "sebebini kullanmak için yetkin yok");
            cmd(rehber, "uyar");
            notContains(rehber.take(), "siyaset »");
            eq(tab(rehber, "uyar", "Ali", "si"), List.of());
        });
        test("Tab: uyarı sebepleri tamamlanır", () -> {
            fresh();
            eq(tab(rehber, "uyar", "Ali", "").size(), 9);
            eq(tab(rehber, "uyar", "Ali", "bü"), List.of("buyuk-harf"));
        });
        test("Not kaydedilir, /cezagecmisi uyarı sayacını gösterir", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "kufur", "genel", "sohbet");
            eq(warnsOf(ali).get(0).note(), "genel sohbet");
            cmd(rehber, "cezagecmisi", "Ali");
            List<String> m = rehber.take();
            contains(m, "Uyarı Küfür");
            contains(m, "Uyarı » Küfür: 1/2");
        });
    }

    // =====================================================================
    static void countingTests() throws Exception {
        group("15. Uyarı sayımı ve otomatik mute");
        test("Aynı sebepten 2. uyarı → otomatik mute (küfür: 4 saat)", () -> {
            fastCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            waitCooldown();
            rehber.take();
            ali.take();
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(rehber.take(), "Ali aynı sebepten 2. kez uyarıldı (Küfür) ve otomatik susturuldu: 4 saat (Küfür)");
            yes(!chat(ali), "susturulmadı");
            Punishment mute = mutesOf(ali).get(0);
            eq(mute.reasonKey() + " / " + mute.note(), "kufur / Otomatik: 2. uyarı (Küfür)");
        });
        test("Otomatik mute'ta oyuncu bilgilendirilir ve mute ekranı çıkar", () -> {
            fastCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            waitCooldown();
            ali.take();
            ali.titles.clear();
            ali.sounds.clear();
            cmd(rehber, "uyar", "Ali", "kufur");
            List<String> m = ali.take();
            contains(m, "Aynı sebepten (Küfür) 2. kez uyarıldın ve otomatik olarak susturuldun.");
            contains(m, "Susturuldunuz!");
            contains(m, "Kalan Süre: 4 saat");
            yes(!chat(ali), "otomatik mute sohbeti engellemedi");
            Punishment mute = mutesOf(ali).getFirst();
            assertMuteFrame(ali, mute.staff(), "Küfür", "4 saat");
            eq(ali.titles, List.of("SUSTURULDUN | Küfür - 4 saat"));
            eq(ali.sounds, List.of("minecraft:block.anvil.land"));
        });
        test("Farklı sebeplerin uyarıları toplanmaz (küfür + hakaret = mute yok)", () -> {
            fastCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "hakaret");
            contains(rehber.take(), "Ali uyarıldı: Hakaret (1/2)");
            eq(mutesOf(ali).size(), 0);
        });
        test("Eşik 3 olan sebep (büyük harf): 1/3 → 2/3 → 3. uyarıda spam mute'u", () -> {
            fastCooldown();
            cmd(rehber, "uyar", "Ali", "caps");
            contains(ali.take(), "Bu sebepten 2 uyarı daha alırsan susturulacaksın.");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "caps");
            contains(ali.take(), "bir kez daha uyarılırsan 10 dakika susturulacaksın");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "caps");
            contains(rehber.take(), "3. kez uyarıldı (Büyük Harf Kullanımı) ve otomatik susturuldu: 10 dakika (Spam / Flood / Chat Kirletme)");
        });
        test("Otomatik mute, spam'in 'önce uyarı' adımını atlar (uyarı zaten verildi)", () -> {
            fastCooldown();
            cmd(rehber, "uyar", "Ali", "spam");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "spam");
            eq(mutesOf(ali).size(), 1);
        });
        test("Otomatik mute süresi mute sisteminin tekrar kurallarıyla artar (küfür geçmişi → 8 saat)", () -> {
            fastCooldown();
            long now = System.currentTimeMillis();
            insert(ali.getUniqueId(), "Ali", Type.SEBEPLI, "kufur", "saygi", now - 2 * DAY, now - 2 * DAY + 4 * HOUR);
            plugin.service().loadOnline(ali.getUniqueId());
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(ali.take(), "bir kez daha uyarılırsan 8 saat susturulacaksın");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(rehber.take(), "otomatik susturuldu: 8 saat");
        });
        test("Kategori ekstrası da uygulanır (hakaret mute geçmişi + küfür uyarıları → 8 saat)", () -> {
            fastCooldown();
            cmd(rehber, "sustur", "Ali", "hakaret");
            cmd(asistan, "susturkaldir", "Ali");
            cmd(rehber, "uyar", "Ali", "kufur");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(rehber.take(), "otomatik susturuldu: 8 saat");
        });
        test("Susturmadan sonra sayım sıfırlanır: sonraki uyarı tekrar 1/2", () -> {
            fastCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            cmd(asistan, "susturkaldir", "Ali");
            waitCooldown();
            rehber.take();
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(rehber.take(), "Ali uyarıldı: Küfür (1/2)");
            eq(mutesOf(ali).size(), 1);
        });
        test("7 günden eski uyarı sayılmaz", () -> {
            fresh();
            long now = System.currentTimeMillis();
            insert(ali.getUniqueId(), "Ali", Type.UYARI, "kufur", Punishment.WARN_CATEGORY, now - 8 * DAY, now - 8 * DAY);
            plugin.service().loadOnline(ali.getUniqueId());
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(rehber.take(), "Ali uyarıldı: Küfür (1/2)");
            eq(mutesOf(ali).size(), 0);
        });
        test("6 günlük uyarı hâlâ sayılır → mute", () -> {
            fresh();
            long now = System.currentTimeMillis();
            insert(ali.getUniqueId(), "Ali", Type.UYARI, "kufur", Punishment.WARN_CATEGORY, now - 6 * DAY, now - 6 * DAY);
            plugin.service().loadOnline(ali.getUniqueId());
            cmd(rehber, "uyar", "Ali", "kufur");
            eq(mutesOf(ali).size(), 1);
        });
        test("unutma-suresi config'den değişir (1 gün)", () -> {
            fresh(c -> put(c, "uyari-sistemi.unutma-suresi", "1g"), null, null);
            long now = System.currentTimeMillis();
            insert(ali.getUniqueId(), "Ali", Type.UYARI, "kufur", Punishment.WARN_CATEGORY, now - 2 * DAY, now - 2 * DAY);
            plugin.service().loadOnline(ali.getUniqueId());
            cmd(rehber, "uyar", "Ali", "kufur");
            eq(mutesOf(ali).size(), 0);
        });
        test("/uyarikaldir: sayılan uyarılar kaldırılır, bekleme de sıfırlanır", () -> {
            fresh();
            cmd(rehber, "uyar", "Ali", "kufur");
            cmd(asistan, "uyarikaldir", "Ali");
            contains(asistan.take(), "Ali oyuncusunun 1 uyarısı kaldırıldı.");
            contains(rehber.take(), "[Uyarı Kaldırıldı] Asistan » Ali (1)");
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(rehber.take(), "Ali uyarıldı: Küfür (1/2)");
        });
        test("/uyarikaldir <oyuncu> <sebep> yalnızca o sebebi kaldırır", () -> {
            fastCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "hakaret");
            cmd(asistan, "uyarikaldir", "Ali", "hakaret");
            contains(asistan.take(), "1 uyarısı kaldırıldı");
            eq(warnsOf(ali).stream().filter(p -> !p.removed()).map(Punishment::reasonKey).toList(), List.of("kufur"));
        });
        test("/uyarikaldir: uyarısı yoksa bilgi verir; rehberin izni yoktur", () -> {
            fresh();
            cmd(asistan, "uyarikaldir", "Ali");
            contains(asistan.take(), "Ali oyuncusunun sayılan bir uyarısı yok");
            cmd(rehber, "uyarikaldir", "Ali");
            contains(rehber.take(), "yetkin yok");
        });
        test("'uzat' modunda zaten susturulmuş oyuncuda otomatik mute sona eklenir", () -> {
            fresh(c -> { put(c, "genel.islem-bekleme-suresi", "1sn"); put(c, "genel.aktif-susturmada", "uzat"); }, null, null);
            cmd(asistan, "msustur", "Ali", "1sa");
            waitCooldown();
            cmd(rehber, "uyar", "Ali", "kufur");
            waitCooldown();
            rehber.take();
            cmd(rehber, "uyar", "Ali", "kufur");
            List<String> m = rehber.take();
            contains(m, "otomatik susturuldu: 4 saat");
            contains(m, "mevcut cezanın sonuna eklendi");
            List<Punishment> h = history(ali.getUniqueId()).stream().filter(x -> x.type() != Type.UYARI).toList();
            eq(h.get(1).start(), h.get(0).end());
        });
        test("Varsayılan: susturulmuş oyuncuya uyarı da atılmaz", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "1sn"), null, null);
            cmd(asistan, "msustur", "Ali", "1sa", "reklam");
            waitCooldown();
            rehber.take();
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(rehber.take(), "Ali zaten susturulmuş, yeni ceza uygulanmadı. Kalan: 59 dakika");
            eq(warnsOf(ali).size(), 0);
            notContains(ali.take(), "seni uyardı");
        });
        test("/uyar spam sonrası /sustur spam doğrudan susturur (uyarı adımı atlanır)", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "yok"), null, null);
            cmd(rehber, "uyar", "Ali", "spam");
            rehber.take();
            cmd(rehber, "sustur", "Ali", "spam");
            contains(rehber.take(), "Ali susturuldu: 10 dakika");
        });
        test("Yalnızca uyarı sebebi (mute-sebebi: yok) hiç susturmaz", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "1sn"), null, w -> put(w, "sebepler.kufur.mute-sebebi", "yok"));
            for (int i = 0; i < 3; i++) {
                cmd(rehber, "uyar", "Ali", "kufur");
                waitCooldown();
            }
            contains(rehber.messages, "Ali uyarıldı: Küfür (3/-)");
            eq(mutesOf(ali).size(), 0);
            cmd(rehber, "uyar");
            contains(rehber.take(), "kufur » Küfür (yalnızca uyarı)");
        });
    }

}
