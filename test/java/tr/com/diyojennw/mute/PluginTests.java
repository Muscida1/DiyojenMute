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
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

import static tr.com.diyojennw.mute.TestKit.*;
import static tr.com.diyojennw.mute.ConfigTextTests.assertStyle;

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
        for (TestPlayer p : List.of(ali, izleyici, rehber, asistan, admin)) join(p);
        for (TestPlayer p : List.of(ali, izleyici, rehber, asistan, admin)) p.take();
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

    static boolean chat(TestPlayer p) {
        AsyncChatEvent e = new AsyncChatEvent(p);
        guard().onChat(e);
        return !e.isCancelled();
    }

    static boolean command(TestPlayer p, String line) {
        PlayerCommandPreprocessEvent e = new PlayerCommandPreprocessEvent(p, line);
        guard().onCommand(e);
        return !e.isCancelled();
    }

    static void run() throws Exception {
        startupTests();
        muteCommandTests();
        manualAndUnmuteTests();
        historyTests();
        chatGuardTests();
        adminTests();
        if (plugin != null) plugin.onDisable();
    }

    // =====================================================================
    static void startupTests() throws Exception {
        group("7. Eklentinin açılması");
        test("7 komut ve sohbet dinleyicisi kaydedilir", () -> {
            start();
            for (String c : List.of("sustur", "msustur", "susturkaldir", "cezagecmisi", "uyar", "uyarikaldir", "cezasistemi")) {
                yes(plugin.getCommand(c).executor != null && plugin.getCommand(c).completer != null, c + " kaydedilmedi");
            }
            eq(Bukkit.PLUGIN_MANAGER.listeners.size(), 1);
            yes(!Bukkit.PLUGIN_MANAGER.disabled, "eklenti kapandı");
        });
        test("Varsayılan sebepler.yml veri klasörüne çıkarılır", () -> {
            start();
            yes(reasonsFileData() != null && reasonsFileData().containsKey("kategoriler"), "sebepler.yml oluşmadı");
        });
        test("Açılışta konsola özet yazılır (4 kategori, 13 sebep, 9 uyarı sebebi)", () -> {
            start();
            yes(JavaPlugin.LOG.stream().anyMatch(l -> l.contains("4 kategori, 13 sebep, 9 uyarı sebebi")), "log: " + JavaPlugin.LOG);
        });
        test("Veritabanı açılamazsa eklenti kendini güvenle kapatır", () -> {
            start(c -> put(c, "veritabani.tur", "mysql"), null); // test ortamında MySQL sürücüsü yok
            yes(Bukkit.PLUGIN_MANAGER.disabled, "eklenti kapanmadı");
            yes(JavaPlugin.LOG.stream().anyMatch(l -> l.contains("Veritabanına bağlanılamadı")), "hata yazılmadı");
        });
        test("Sunucu açıkken yüklenirse içerideki oyuncuların cezası da uygulanır", () -> {
            start();
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            cmd(new Console(), "sustur", "Veli", "hakaret");
            plugin.onDisable();
            TestPlayer stillOnline = veli;
            Bukkit.PLUGIN_MANAGER.listeners.clear();
            JavaPlugin.nextDataFolder = plugin.getDataFolder();
            plugin = new DiyojenMute();
            plugin.onEnable();
            flush();
            yes(!chat(stillOnline), "yeniden yüklemeden sonra konuşabildi");
        });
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
            yes(settings.broadcast, "eksik ayarda duyuru kapalı");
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

    // =====================================================================
    static void assertMuteFrame(TestPlayer player, String staff, String reason, String time) {
        String bar = " ".repeat(52);
        List<String> expected = List.of(bar, "Susturuldunuz!", "Susturan: " + staff,
                "Sebep: " + reason, "Kalan Süre: " + time, bar);
        eq(player.take(), expected);
        var message = player.components.getLast();
        eq(Messages.plain(message), String.join("\n", expected));
        assertStyle(List.of(message), bar, style -> style.color() == NamedTextColor.DARK_GRAY
                && style.decoration(TextDecoration.STRIKETHROUGH) == TextDecoration.State.TRUE);
        for (String label : List.of("Susturuldunuz!", "Susturan:", "Sebep:", "Kalan Süre:")) {
            assertStyle(List.of(message), label, style -> style.color() == NamedTextColor.WHITE);
        }
        for (String value : List.of(staff, reason, time)) {
            assertStyle(List.of(message), value, style -> style.color() == NamedTextColor.GREEN);
        }
    }

    static void chatGuardTests() throws Exception {
        group("11. Sohbet ve komut engeli");
        test("Susturulmamış oyuncu konuşabilir", () -> {
            fresh();
            yes(chat(ali), "engellendi");
        });
        test("Eski ayarda bekleme varsayılanı 3 sn; iptal ve bildirim birbirinden bağımsız", () -> {
            fresh();
            eq(plugin.settings().mutedMessageCooldown, 3000L);
            cmd(rehber, "sustur", "Ali", "hakaret");
            ali.take();
            yes(!chat(ali), "ilk sohbet engellenmedi");
            eq(ali.take().size(), 6);
            yes(!chat(ali), "ikinci sohbet engellenmedi");
            yes(!command(ali, "/msg Veli selam"), "komut engellenmedi");
            AsyncPlayerChatEvent legacy = new AsyncPlayerChatEvent(ali);
            guard().onLegacyChat(legacy);
            yes(legacy.isCancelled(), "eski sohbet engellenmedi");
            eq(ali.take(), List.of());
            Thread.sleep(3000);
            yes(!chat(ali), "bekleme dolunca sohbet engellenmedi");
            eq(ali.take().size(), 6);
        });
        test("Bekleme yok ise her engellenen denemede altı satır görünür", () -> {
            fresh(c -> put(c, "genel.susturulmus-mesaj-bekleme", "yok"), null);
            cmd(admin, "msustur", "Ali", "sinirsiz", "İstek");
            assertMuteFrame(ali, "Admin", "İstek", "Sınırsız");
            yes(!chat(ali), "ilk sohbet engellenmedi");
            assertMuteFrame(ali, "Admin", "İstek", "Sınırsız");
            yes(!chat(ali), "ikinci sohbet engellenmedi");
            assertMuteFrame(ali, "Admin", "İstek", "Sınırsız");
        });
        test("Susturulmuş oyuncu yazamaz, kalan süreyi görür", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            ali.take();
            yes(!chat(ali), "konuşabildi");
            assertMuteFrame(ali, "Rehber", "Hakaret", "2 saat");
        });
        test("Eski sohbet olayı da engellenir (EssentialsChat/LPC uyumu)", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            AsyncPlayerChatEvent e = new AsyncPlayerChatEvent(ali);
            guard().onLegacyChat(e);
            yes(e.isCancelled(), "eski olay engellenmedi");
        });
        test("Özel mesaj komutları engellenir: /msg, /r, /MSG, /essentials:msg", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            ali.take();
            for (String c : List.of("/msg Veli selam", "/r selam", "/MSG Veli x", "/essentials:msg Veli x", "/tell Veli x")) yes(!command(ali, c), c + " engellenmedi");
            assertMuteFrame(ali, "Rehber", "Hakaret", "2 saat");
        });
        test("Diğer komutlar serbest: /spawn, /msustur'a benzeyen /msgtoggle", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            yes(command(ali, "/spawn"), "/spawn engellendi");
            yes(command(ali, "/msgtoggle"), "/msgtoggle engellendi");
        });
        test("Susturulmamış oyuncunun /msg kullanımı serbest", () -> {
            fresh();
            yes(command(ali, "/msg Veli selam"), "engellendi");
        });
        test("Süresi dolmuş ceza engellemez", () -> {
            fresh();
            long now = System.currentTimeMillis();
            insert(ali.getUniqueId(), "Ali", Type.SEBEPLI, "hakaret", "saygi", now - 3 * HOUR, now - HOUR);
            yes(chat(ali), "süresi dolan ceza engelledi");
        });
        test("Girişte kalan süre bildirilir", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "kufur");
            quit(ali);
            ali.take();
            join(ali);
            assertMuteFrame(ali, "Rehber", "Küfür", "4 saat");
        });
        test("giriste-bildir: false → girişte mesaj yok", () -> {
            fresh(c -> put(c, "genel.giriste-bildir", false), null);
            cmd(rehber, "sustur", "Ali", "kufur");
            quit(ali);
            ali.take();
            join(ali);
            eq(ali.take(), List.of());
        });
        test("Girişi engellenen (ban vb.) oyuncu önbelleğe alınmaz", () -> {
            fresh();
            TestPlayer banli = oyuncu("Banli");
            guard().onPreLogin(new AsyncPlayerPreLoginEvent(banli.getUniqueId(), "Banli", AsyncPlayerPreLoginEvent.Result.KICK_BANNED));
            insert(banli.getUniqueId(), "Banli", Type.SEBEPLI, "hakaret", "saygi", System.currentTimeMillis(), System.currentTimeMillis() + HOUR);
            yes(plugin.service().activeMute(banli.getUniqueId(), System.currentTimeMillis()).isEmpty(), "önbelleğe alındı");
        });
        test("Çıkışta önbellek boşaltılır", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "kufur");
            quit(ali);
            yes(plugin.service().activeMute(ali.getUniqueId(), System.currentTimeMillis()).isEmpty(), "önbellek boşaltılmadı");
        });
        test("engellenen-komutlar listesi config'den değiştirilebilir", () -> {
            fresh(c -> put(c, "genel.engellenen-komutlar", new ArrayList<>(List.of("ozelkomut"))), null);
            cmd(rehber, "sustur", "Ali", "hakaret");
            yes(!command(ali, "/ozelkomut"), "yeni komut engellenmedi");
            yes(command(ali, "/msg x"), "listeden çıkarılan komut hâlâ engelli");
        });
    }

    // =====================================================================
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
