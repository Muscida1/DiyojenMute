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

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.*;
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
        for (TestPlayer p : List.of(ali, rehber, rehber2, asistan, admin)) join(p);
        for (TestPlayer p : List.of(ali, rehber, rehber2, asistan, admin)) p.take();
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

    static boolean chat(TestPlayer p) {
        AsyncChatEvent e = new AsyncChatEvent(p);
        guard().onChat(e);
        return !e.isCancelled();
    }

    static List<Punishment> warnsOf(TestPlayer p) throws Exception {
        return history(p.getUniqueId()).stream().filter(Punishment::isWarnCommand).toList();
    }

    static List<Punishment> mutesOf(TestPlayer p) throws Exception {
        return history(p.getUniqueId()).stream().filter(x -> x.type() == Type.SEBEPLI).toList();
    }

    static void run() throws Exception {
        settingsTests();
        commandTests();
        countingTests();
        offlineAndScreenTests();
        newPlayerTests();
        adminTests();
        storageTests();
        if (plugin != null) plugin.onDisable();
    }

    // =====================================================================
    static void settingsTests() {
        group("13. Uyarı ayarları (uyarilar.yml + config.yml)");
        test("9 uyarı sebebi hatasız yüklenir, bağlı mute sebepleri doğru", () -> {
            List<String> errors = new ArrayList<>();
            Settings s = UnitTests.settings(TestData.config(), TestData.reasons(), errors);
            yes(errors.isEmpty(), "hata: " + errors);
            eq(s.warnReasons.size(), 9);
            WarnReason caps = s.findWarnReason("caps");
            eq(caps.key() + "→" + caps.muteReasonKey() + "@" + caps.threshold(), "buyuk-harf→spam@3");
            eq(s.findWarnReason("Küfür").message(), "Sunucumuzda küfür etmek yasaktır.");
        });
        test("Genel uyarı ayarları: bekleme 30sn, unutma 7g, yeni oyuncu 3sa + 5 hariç sebep", () -> {
            Settings s = UnitTests.defaults();
            eq(s.actionCooldown, 30 * SEC);
            eq(s.warnForget, 7 * DAY);
            eq(s.newPlayerProtection, true);
            eq(s.newPlayerPlaytime, 3 * HOUR);
            eq(s.newPlayerExcluded, Set.of("dini-degerler", "milli-degerler", "irkcilik", "cinsel-kimlik", "ailevi-kufur"));
        });
        test("Ekran ayarları saniyeden tick'e çevrilir", () -> {
            Screen sc = UnitTests.defaults().warnScreen;
            eq(sc.fadeIn() + "/" + sc.stay() + "/" + sc.fadeOut(), "10/100/20");
            eq(sc.sound(), "minecraft:entity.villager.no");
        });
        test("Olmayan mute sebebine bağlı uyarı: hata bildirilir, otomatik mute kapanır", () -> {
            Map<String, Object> w = TestData.warns();
            put(w, "sebepler.kufur.mute-sebebi", "olmayan");
            List<String> errors = new ArrayList<>();
            Settings s = UnitTests.settings(TestData.config(), TestData.reasons(), w, errors);
            yes(errors.stream().anyMatch(e -> e.contains("kufur.mute-sebebi")), "hata yok: " + errors);
            eq(s.findWarnReason("kufur").mutes(), false);
        });
        test("mute-sebebi: yok → yalnızca uyarı; mute-icin-uyari: 0 → hiç mute", () -> {
            Map<String, Object> w = TestData.warns();
            put(w, "sebepler.kufur.mute-sebebi", "yok");
            put(w, "sebepler.hakaret.mute-icin-uyari", 0);
            Settings s = UnitTests.settings(TestData.config(), TestData.reasons(), w, null);
            eq(s.findWarnReason("kufur").mutes(), false);
            eq(s.findWarnReason("hakaret").mutes(), false);
        });
        test("Uyarı takma adı çakışması bildirilir", () -> {
            Map<String, Object> w = TestData.warns();
            put(w, "sebepler.hakaret.takma-adlar", new ArrayList<>(List.of("caps")));
            List<String> errors = new ArrayList<>();
            UnitTests.settings(TestData.config(), TestData.reasons(), w, errors);
            yes(errors.stream().anyMatch(e -> e.contains("'caps'")), "hata yok");
        });
        test("uyarilar.yml yoksa /uyar sebepsiz kalır ama eklenti çalışır", () -> {
            List<String> errors = new ArrayList<>();
            Settings s = UnitTests.settings(TestData.config(), TestData.reasons(), new LinkedHashMap<>(), errors);
            eq(s.warnReasons.size(), 0);
            eq(s.reasonCount(), 13);
        });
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
            PluginTests.assertMuteFrame(ali, mute.staff(), "Küfür", "4 saat");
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

    // =====================================================================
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

    // =====================================================================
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

    // =====================================================================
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
            eq(plugin.settings().warnReasons.size(), 9);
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

    // =====================================================================
    static void storageTests() throws Exception {
        group("19. Veritabanı geçişi (1.0.0 → 1.1.0)");
        test("Eski tabloya 'goruldu' sütunu eklenir, eski kayıtlar korunur", () -> {
            File dir = Files.createTempDirectory("dm-migrate").toFile();
            String url = "jdbc:sqlite:" + new File(dir, "eski.db").getAbsolutePath();
            try (Connection c = DriverManager.getConnection(url); Statement st = c.createStatement()) {
                st.executeUpdate("CREATE TABLE diyojen_cezalar (id INTEGER PRIMARY KEY AUTOINCREMENT, oyuncu_uuid VARCHAR(36) NOT NULL, oyuncu_adi VARCHAR(32), tur VARCHAR(16) NOT NULL, sebep VARCHAR(64), kategori VARCHAR(64), sebep_adi VARCHAR(255), yetkili VARCHAR(64), aciklama VARCHAR(255), baslangic BIGINT NOT NULL, bitis BIGINT NOT NULL, kaldiran VARCHAR(64), kaldirilma BIGINT NOT NULL DEFAULT 0)");
                st.executeUpdate("INSERT INTO diyojen_cezalar (oyuncu_uuid, oyuncu_adi, tur, sebep, kategori, sebep_adi, yetkili, aciklama, baslangic, bitis) VALUES ('" + ali().toString() + "', 'Ali', 'SEBEPLI', 'kufur', 'saygi', 'Küfür', 'R', '', 1, 2)");
            }
            Storage db = new Storage(url, null, null, false);
            db.open();
            List<Punishment> rows = db.load(ali());
            eq(rows.size(), 1);
            eq(rows.get(0).seen(), true);
            db.insert(new Punishment(0, ali(), "Ali", Type.UYARI, "kufur", Punishment.WARN_CATEGORY, "Küfür", "R", "", 3, 3, null, 0, false));
            eq(db.load(ali()).get(1).seen(), false);
            db.close();
        });
        test("Geçiş iki kez çalışsa da sorun çıkmaz", () -> {
            File dir = Files.createTempDirectory("dm-migrate2").toFile();
            Storage db = new Storage("jdbc:sqlite:" + new File(dir, "x.db").getAbsolutePath(), null, null, false);
            db.open();
            db.open();
            db.close();
        });
        test("Görüldü işareti kaydedilir", () -> {
            File dir = Files.createTempDirectory("dm-seen").toFile();
            Storage db = new Storage("jdbc:sqlite:" + new File(dir, "s.db").getAbsolutePath(), null, null, false);
            db.open();
            Punishment p = db.insert(new Punishment(0, ali(), "Ali", Type.UYARI, "kufur", Punishment.WARN_CATEGORY, "Küfür", "R", "", 3, 3, null, 0, false));
            db.markSeen(p.id());
            eq(db.byId(p.id()).orElseThrow().seen(), true);
            db.close();
        });
    }

    private static UUID ali() {
        return UUID.nameUUIDFromBytes("test:Ali".getBytes());
    }
}
