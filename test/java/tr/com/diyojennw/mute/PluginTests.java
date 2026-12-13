package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Punishment.Type;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;

import static tr.com.diyojennw.mute.TestKit.*;

/** Eklentinin sahte sunucuda uçtan uca testleri: açılış, komutlar, sohbet engeli, admin düzenleyici. */
@SuppressWarnings({"deprecation", "unchecked"})
final class PluginTests {

    private PluginTests() {}

    static TestPlayer ali, rehber, asistan, admin, izleyici;

    /** Temiz bir sunucu: Ali (oyuncu), Rehber, Asistan, Admin ve bildirim izni olmayan bir izleyici. */
    static void fresh(java.util.function.Consumer<Map<String, Object>> config, java.util.function.Consumer<Map<String, Object>> reasons) throws Exception {
        start(config, reasons);
        ali = oyuncu("Ali");
        izleyici = oyuncu("Izleyici");
        rehber = TestKit.rehber("Rehber");
        asistan = TestKit.asistan("Asistan");
        admin = TestKit.admin("Admin");
        joinAndClear(ali, izleyici, rehber, asistan, admin);
    }

    static void fresh() throws Exception {
        fresh(null, null);
    }

    /** İşlem kilidi kapalı: aynı oyuncuya art arda işlem senaryoları için. */
    static final java.util.function.Consumer<Map<String, Object>> NO_LOCK = c -> put(c, "genel.islem-bekleme-suresi", "yok");
    /** 1.1.0 davranışı (isteğe bağlı): cezalar üst üste biner, kilit kapalı. */
    static final java.util.function.Consumer<Map<String, Object>> STACKING = c -> {
        put(c, "genel.aktif-susturmada", "uzat");
        put(c, "genel.islem-bekleme-suresi", "yok");
    };

    /** Daha önce alınmış ve bitmiş bir ceza (1 gün önce) — süre artışı senaryoları için. */
    static void pastMute(TestPlayer p, String reason, String category, long length) throws Exception {
        long now = System.currentTimeMillis();
        insert(p.getUniqueId(), p.getName(), Type.SEBEPLI, reason, category, now - DAY, now - DAY + length);
        plugin.service().loadOnline(p.getUniqueId());
    }

    static void run() throws Exception {
        PluginLifecycleTests.startupTests();
        muteCommandTests();
        manualAndUnmuteTests();
        historyTests();
        ChatGuardTests.chatGuardTests();
        AdminCommandTests.adminTests();
        if (plugin != null) plugin.onDisable();
    }

    // =====================================================================
    static void muteCommandTests() throws Exception {
        group("8. /sustur");
        test("İzni olmayan oyuncu kullanamaz", () -> {
            fresh();
            cmd(ali, "sustur", "Izleyici", "hakaret");
            contains(ali.take(), "Bunu yapmak için yetkin yok");
            eq(history(izleyici.getUniqueId()).size(), 0);
        });
        test("Argümansız: kullanım + kategorili sebep listesi", () -> {
            fresh();
            cmd(rehber, "sustur");
            List<String> m = rehber.take();
            contains(m, "Kullanım: /sustur <oyuncu> <sebep>");
            contains(m, "Saygı");
            contains(m, "hakaret » Hakaret (2 saat, tekrar: x2)");
            contains(m, "spam » Spam / Flood / Chat Kirletme (10 dakika, önce uyarı, tekrar: x3)");
        });
        test("Bilinmeyen oyuncu", () -> {
            fresh();
            cmd(rehber, "sustur", "Hayalet", "hakaret");
            contains(rehber.take(), "'Hayalet' adında bir oyuncu bulunamadı");
        });
        test("Bilinmeyen sebep", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "xyz");
            contains(rehber.take(), "'xyz' diye bir sebep yok");
        });
        test("Admin örneği: /sustur Ali Hakaret → 2 saat", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "Hakaret");
            List<String> m = rehber.take();
            contains(m, "Ali susturuldu: 2 saat (Hakaret)");
            contains(m, "Temel süre: 2 saat | Hafızadaki ihlal: 0 aynı, 0 farklı sebep");
            Punishment p = history(ali.getUniqueId()).get(0);
            eq(p.type() + "/" + p.reasonKey() + "/" + (p.end() - p.start()), "SEBEPLI/hakaret/" + 2 * HOUR);
        });
        test("Susturulan oyuncuya sebep, süre ve yetkili bildirilir", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "kufur");
            assertMuteFrame(ali, "Rehber", "Küfür", "4 saat");
        });
        test("Bildirim yalnızca bildirim izni olanlara ve konsola gider", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            contains(asistan.take(), "[Mute] Rehber » Ali | 2 saat | Hakaret");
            notContains(izleyici.take(), "[Mute]");
            notContains(rehber.take(), "[Mute]"); // komutu yazan tekrar bildirim almaz
            yes(JavaPlugin.LOG.stream().anyMatch(l -> l.contains("[Mute] Rehber » Ali")), "konsola yazılmadı");
        });
        test("Not eklenebilir ve kaydedilir", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret", "genel", "sohbette", "hakaret");
            eq(history(ali.getUniqueId()).get(0).note(), "genel sohbette hakaret");
        });
        test("aktif-susturmada: uzat (isteğe bağlı) → 2. hakaret sona eklenir, 4 saat, toplam 6 saat", () -> {
            fresh(STACKING, null);
            cmd(rehber, "sustur", "Ali", "hakaret");
            rehber.take();
            cmd(rehber, "sustur", "Ali", "hakaret");
            List<String> m = rehber.take();
            contains(m, "Ali susturuldu: 4 saat");
            contains(m, "mevcut cezanın sonuna eklendi. Toplam kalan: 6 saat");
            List<Punishment> h = history(ali.getUniqueId());
            eq(h.get(1).start(), h.get(0).end());
        });
        test("Admin örneği: küfürden sonra hakaret → ekstra süreyle 4 saat", () -> {
            fresh();
            pastMute(ali, "kufur", "saygi", 4 * HOUR); // dün küfürden susturulmuştu
            cmd(rehber, "sustur", "Ali", "hakaret");
            contains(rehber.take(), "Hafızadaki ihlal: 0 aynı, 1 farklı sebep");
            List<Punishment> h = history(ali.getUniqueId());
            eq(h.get(1).end() - h.get(1).start(), 4 * HOUR);
        });
        test("Varsayılan: susturulmuş oyuncuya ikinci ceza atılmaz", () -> {
            fresh(NO_LOCK, null);
            cmd(rehber, "sustur", "Ali", "hakaret");
            rehber.take();
            cmd(rehber, "sustur", "Ali", "kufur");
            contains(rehber.take(), "Ali zaten susturulmuş, yeni ceza uygulanmadı. Kalan: 2 saat (Hakaret, Rehber)");
            eq(history(ali.getUniqueId()).size(), 1);
        });
        test("Sınırsız susturma varken yeni ceza 'uzat' modunda da reddedilir", () -> {
            fresh(STACKING, null);
            cmd(rehber, "sustur", "Ali", "din");
            contains(rehber.take(), "Ali susturuldu: Sınırsız (Dini Değerlere Küfür / Hakaret)");
            cmd(rehber, "sustur", "Ali", "hakaret");
            contains(rehber.take(), "zaten susturulmuş, yeni ceza uygulanmadı. Kalan: Sınırsız");
        });
        test("Spam ilk seferde yalnızca uyarı verir, oyuncu konuşabilir", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "flood");
            contains(rehber.take(), "Ali oyuncusuna Spam / Flood / Chat Kirletme uyarısı verildi. Devam ederse 10 dakika susturulacak.");
            contains(ali.take(), "Spam / Flood / Chat Kirletme nedeniyle uyarıldın");
            contains(asistan.take(), "[Uyarı] Rehber » Ali");
            yes(chat(ali), "uyarıda susturuldu");
            eq(history(ali.getUniqueId()).get(0).type(), Type.UYARI);
        });
        test("Spam uyarıdan sonra → 10 dk susturma", () -> {
            fresh(NO_LOCK, null);
            cmd(rehber, "sustur", "Ali", "spam");
            cmd(rehber, "sustur", "Ali", "spam");
            contains(rehber.take(), "Ali susturuldu: 10 dakika");
            yes(!chat(ali), "konuşabildi");
        });
        test("Çevrimdışı (daha önce girmiş) oyuncu susturulabilir, girince engellenir", () -> {
            fresh();
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            quit(veli);
            cmd(rehber, "sustur", "veli", "kufur");
            contains(rehber.take(), "Veli susturuldu: 4 saat");
            join(veli);
            contains(veli.take(), "Susturuldunuz!");
            yes(!chat(veli), "konuşabildi");
        });
        test("Muaf yetkili susturulamaz", () -> {
            fresh();
            cmd(rehber, "sustur", "Admin", "hakaret");
            contains(rehber.take(), "Admin susturulamaz");
            eq(history(admin.getUniqueId()).size(), 0);
        });
        test("Özel yetkili sebep: izni olmayan kullanamaz, listede görmez", () -> {
            fresh(null, r -> put(r, "kategoriler.kutsal.sebepler.dini-degerler.yetki", "diyojenmute.sebep.agir"));
            cmd(rehber, "sustur", "Ali", "din");
            contains(rehber.take(), "'Dini Değerlere Küfür / Hakaret' sebebini kullanmak için yetkin yok");
            cmd(rehber, "sustur");
            notContains(rehber.take(), "dini-degerler");
            rehber.perms.add("diyojenmute.sebep.agir");
            cmd(rehber, "sustur", "Ali", "din");
            contains(rehber.take(), "Ali susturuldu: Sınırsız");
        });
        test("Duyuruyu izleyici alır; susturulan oyuncu ve yetkili kendi mesajlarını alır", () -> {
            fresh(c -> put(c, "genel.herkese-duyur", true), null);
            cmd(rehber, "sustur", "Ali", "hakaret");
            contains(izleyici.take(), "Ali susturuldu. (Hakaret)");
            assertMuteFrame(ali, "Rehber", "Hakaret", "2 saat");
            List<String> staffMessages = asistan.take();
            contains(staffMessages, "[Mute] Rehber » Ali | 2 saat | Hakaret");
            notContains(staffMessages, "Ali susturuldu. (Hakaret)");
        });
        test("herkese-duyur: false → kimse genel duyuru almaz", () -> {
            fresh(c -> put(c, "genel.herkese-duyur", false), null);
            cmd(rehber, "sustur", "Ali", "hakaret");
            eq(izleyici.take(), List.of());
            for (TestPlayer player : List.of(ali, rehber, asistan, admin)) {
                notContains(player.take(), "Ali susturuldu. (Hakaret)");
            }
        });
        test("Ayar yoksa susturma duyurusu varsayılan olarak açıktır", () -> {
            Map<String, Object> config = TestData.config();
            ((Map<?, ?>) config.get("genel")).remove("herkese-duyur");
            Settings settings = Settings.load(new YamlConfiguration(config),
                    new YamlConfiguration(TestData.reasons()), new YamlConfiguration(TestData.warns()),
                    java.util.logging.Logger.getAnonymousLogger());
            yes(settings.broadcast(), "eksik ayarda duyuru kapalı");
        });
        test("/msustur duyurusunda yetkili adı doldurulur", () -> {
            fresh(c -> put(c, "mesajlar.duyuru-sustur", "<yetkili>, <oyuncu> oyuncusunu susturdu."), null);
            cmd(asistan, "msustur", "Ali", "30dk", "İstek");
            eq(izleyici.take(), List.of("Asistan, Ali oyuncusunu susturdu."));
            assertMuteFrame(ali, "Asistan", "İstek", "30 dakika");
        });
        test("Uyarı sınırından gelen otomatik mute duyurulur", () -> {
            fresh(NO_LOCK, null);
            cmd(rehber, "uyar", "Ali", "kufur");
            eq(izleyici.take(), List.of());
            cmd(rehber, "uyar", "Ali", "kufur");
            contains(izleyici.take(), "Ali susturuldu. (Küfür)");
            notContains(ali.take(), "Ali susturuldu. (Küfür)");
        });
        test("Konsoldan /sustur çalışır", () -> {
            fresh();
            Console console = new Console();
            cmd(console, "sustur", "Ali", "siyaset");
            contains(console.messages, "Ali susturuldu: 1 saat (Siyaset)");
        });
        test("Tab: oyuncu adları ve sebepler (Türkçe harfle de) tamamlanır", () -> {
            fresh();
            eq(tab(rehber, "sustur", "A").containsAll(List.of("Ali", "Asistan", "Admin")), true);
            eq(tab(rehber, "sustur", "Ali", "").size(), 13);
            eq(tab(rehber, "sustur", "Ali", "Kü"), List.of("kufur"));
            eq(tab(rehber, "sustur", "Ali", "ai"), List.of("ailevi-kufur", "ailevi-deger"));
        });
    }

    // =====================================================================
    static void manualAndUnmuteTests() throws Exception {
        group("9. /msustur ve /susturkaldir");
        test("Rehber /msustur kullanamaz", () -> {
            fresh();
            cmd(rehber, "msustur", "Ali", "10dk");
            contains(rehber.take(), "yetkin yok");
        });
        test("Asistan: /msustur Ali 30dk reklam yaptı", () -> {
            fresh();
            cmd(asistan, "msustur", "Ali", "30dk", "reklam", "yaptı");
            contains(asistan.take(), "Ali susturuldu: 30 dakika (reklam yaptı)");
            contains(ali.take(), "Süre: 30 dakika");
            eq(history(ali.getUniqueId()).get(0).type(), Type.MANUEL);
            yes(!chat(ali), "konuşabildi");
        });
        test("Geçersiz süre reddedilir", () -> {
            fresh();
            cmd(asistan, "msustur", "Ali", "yarım-saat");
            contains(asistan.take(), "'yarım-saat' geçerli bir süre değil");
        });
        test("Asistan 1 günden uzun veremez", () -> {
            fresh();
            cmd(asistan, "msustur", "Ali", "2g");
            contains(asistan.take(), "Rütben en fazla 1 gün susturma atabilir");
            cmd(asistan, "msustur", "Ali", "sinirsiz");
            contains(asistan.take(), "Rütben en fazla 1 gün");
            eq(history(ali.getUniqueId()).size(), 0);
        });
        test("Moderatör 7 güne kadar verebilir", () -> {
            fresh();
            TestPlayer mod = TestKit.asistan("Mod");
            mod.perms.add("diyojenmute.msustur.limit.moderator");
            cmd(mod, "msustur", "Ali", "7g");
            contains(mod.messages, "Ali susturuldu: 7 gün");
        });
        test("Admin sınırsız verebilir", () -> {
            fresh();
            cmd(admin, "msustur", "Ali", "sinirsiz");
            contains(admin.take(), "Ali susturuldu: Sınırsız");
            yes(history(ali.getUniqueId()).get(0).permanent(), "sınırsız değil");
        });
        test("Sebep yazılmazsa '-' kaydedilir", () -> {
            fresh();
            cmd(asistan, "msustur", "Ali", "1sa");
            eq(history(ali.getUniqueId()).get(0).reasonName(), "-");
        });
        test("/msustur sonrası /sustur: süre manuel cezadan etkilenmez", () -> {
            fresh(STACKING, null);
            cmd(asistan, "msustur", "Ali", "1sa");
            cmd(rehber, "sustur", "Ali", "hakaret");
            List<Punishment> h = history(ali.getUniqueId());
            eq(h.get(1).end() - h.get(1).start(), 2 * HOUR);
        });
        test("/susturkaldir: susturma kalkar, oyuncu konuşabilir", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            ali.take();
            cmd(asistan, "susturkaldir", "Ali");
            contains(asistan.take(), "Ali oyuncusunun susturması kaldırıldı");
            contains(ali.take(), "Susturman kaldırıldı");
            contains(rehber.take(), "[Unmute] Asistan » Ali");
            yes(chat(ali), "hâlâ susturulmuş");
            eq(history(ali.getUniqueId()).get(0).removedBy(), "Asistan");
        });
        test("/susturkaldir sıradaki (eklenmiş) cezaları da kaldırır", () -> {
            fresh(STACKING, null);
            cmd(rehber, "sustur", "Ali", "hakaret");
            cmd(rehber, "sustur", "Ali", "hakaret");
            cmd(asistan, "susturkaldir", "Ali");
            yes(history(ali.getUniqueId()).stream().allMatch(Punishment::removed), "kaldırılmayan kayıt var");
            yes(chat(ali), "hâlâ susturulmuş");
        });
        test("Susturulmamış oyuncu için uyarı mesajı", () -> {
            fresh();
            cmd(asistan, "susturkaldir", "Ali");
            contains(asistan.take(), "Ali şu an susturulmuş değil");
        });
        test("Kaldırılan ceza tekrar hesabında sayılır (varsayılan)", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            cmd(asistan, "susturkaldir", "Ali");
            cmd(rehber, "sustur", "Ali", "hakaret");
            List<Punishment> h = history(ali.getUniqueId());
            eq(h.get(1).end() - h.get(1).start(), 4 * HOUR);
        });
        test("Tab: /msustur süre önerileri", () -> {
            fresh();
            eq(tab(asistan, "msustur", "Ali", "1"), List.of("10dk", "1sa", "12sa", "1g"));
        });
    }

    // =====================================================================
    static void historyTests() throws Exception {
        group("10. /cezagecmisi");
        test("Kaydı olmayan oyuncu", () -> {
            fresh();
            cmd(rehber, "cezagecmisi", "Ali");
            contains(rehber.take(), "Ali için kayıt yok");
        });
        test("Kayıtlar en yeni üstte, tür/sebep/süre/durum ile listelenir", () -> {
            fresh(NO_LOCK, null);
            cmd(rehber, "sustur", "Ali", "spam");
            cmd(rehber, "sustur", "Ali", "kufur");
            rehber.take();
            cmd(rehber, "cezagecmisi", "Ali");
            List<String> m = rehber.take();
            contains(m, "Ali ceza geçmişi (2 kayıt, sayfa 1/1)");
            yes(m.get(1).contains("Mute Küfür 4 saat » Rehber [AKTİF]"), "ilk satır: " + m.get(1));
            yes(m.get(2).contains("Uyarı Spam"), "ikinci satır: " + m.get(2));
        });
        test("Kategori hafızası gösterilir", () -> {
            fresh(STACKING, null);
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(rehber, "sustur", "Ali", "hakaret");
            rehber.take();
            cmd(rehber, "cezagecmisi", "Ali");
            contains(rehber.take(), "Hafıza » Saygı: 2 ihlal");
        });
        test("Kaldırılan kayıtta kaldıran kişi görünür", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(asistan, "susturkaldir", "Ali");
            rehber.take();
            cmd(rehber, "cezagecmisi", "Ali");
            contains(rehber.take(), "[kaldıran: Asistan]");
        });
        test("Sayfalama: 10 kayıt → sayfa 2'de 2 kayıt, fazla sayfa son sayfaya döner", () -> {
            fresh();
            long now = System.currentTimeMillis();
            for (int i = 0; i < 10; i++) insert(ali.getUniqueId(), "Ali", Type.MANUEL, "manuel", "", now - (20 - i) * DAY, now - (20 - i) * DAY + HOUR);
            cmd(rehber, "cezagecmisi", "Ali", "2");
            List<String> m = rehber.take();
            contains(m, "(10 kayıt, sayfa 2/2)");
            eq(m.size(), 3);
            cmd(rehber, "cezagecmisi", "Ali", "99");
            contains(rehber.take(), "sayfa 2/2");
        });
        test("Oyuncu izni olmadan geçmiş göremez", () -> {
            fresh();
            cmd(ali, "cezagecmisi", "Ali");
            contains(ali.take(), "yetkin yok");
        });
    }

}
