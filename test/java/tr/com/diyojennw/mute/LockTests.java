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

import org.bukkit.command.PluginCommand;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

import static tr.com.diyojennw.mute.TestKit.*;

/** 1.2.0: bir suça tek ceza — susturulmuş oyuncuya yeni ceza yok, aynı anda işlem yapan yetkililerden yalnızca ilki geçer. */
final class LockTests {

    private LockTests() {}

    static TestPlayer ali, rehber, rehber2, asistan;

    static void fresh(Consumer<Map<String, Object>> config) throws Exception {
        start(config, null, null);
        ali = oyuncu("Ali");
        rehber = TestKit.rehber("Rehber");
        rehber2 = TestKit.rehber("Rehber2");
        asistan = TestKit.asistan("Asistan");
        for (TestPlayer p : List.of(ali, rehber, rehber2, asistan)) join(p);
        for (TestPlayer p : List.of(ali, rehber, rehber2, asistan)) p.take();
    }

    static List<Punishment> mutes(TestPlayer p) throws Exception {
        return history(p.getUniqueId()).stream().filter(x -> x.type() != Type.UYARI).toList();
    }

    static List<Punishment> all(TestPlayer p) throws Exception {
        return history(p.getUniqueId());
    }

    /** n yetkili aynı anda aynı komutu yazar (gerçek iş parçacıklarıyla). */
    static void simultaneously(int n, String command, String... args) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            TestPlayer staff = TestKit.asistan("Yetkili" + i);
            futures.add(pool.submit(() -> {
                go.await();
                PluginCommand pc = plugin.getCommand(command);
                pc.executor.onCommand(staff, pc, command, args);
                return null;
            }));
        }
        go.countDown();
        for (Future<?> f : futures) f.get(10, TimeUnit.SECONDS);
        pool.shutdown();
        flush();
    }

    static void run() throws Exception {
        group("20. Bir suça tek ceza (1.2.0)");

        test("İki rehber art arda /sustur: ilki geçer, ikincisi reddedilir", () -> {
            fresh(null);
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(rehber2, "sustur", "Ali", "hakaret");
            contains(rehber2.take(), "Ali 0 saniye önce Rehber tarafından işlem gördü, ikinci işlem uygulanmadı.");
            eq(mutes(ali).size(), 1);
            eq(mutes(ali).get(0).reasonKey(), "kufur");
        });
        test("Reddedilen işlem oyuncuya ve yetkililere ikinci kez bildirilmez", () -> {
            fresh(null);
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(rehber2, "sustur", "Ali", "hakaret");
            eq(ali.take().stream().filter(m -> m.contains("Susturuldunuz!")).count(), 1L);
            eq(asistan.take().stream().filter(m -> m.contains("[Mute]")).count(), 1L);
        });
        test("Uyarı + mute çakışması: rehber uyarınca diğeri aynı olaya mute atamaz", () -> {
            fresh(null);
            cmd(rehber, "uyar", "Ali", "kufur");
            cmd(rehber2, "sustur", "Ali", "kufur");
            contains(rehber2.take(), "Rehber tarafından işlem gördü");
            eq(mutes(ali).size(), 0);
            yes(PluginTests.chat(ali), "oyuncu susturuldu");
        });
        test("Mute + uyarı çakışması: susturulan oyuncuya aynı anda uyarı da atılamaz", () -> {
            fresh(null);
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(rehber2, "uyar", "Ali", "kufur");
            contains(rehber2.take(), "Rehber tarafından işlem gördü");
            eq(all(ali).size(), 1);
        });
        test("/msustur da kilide tabidir", () -> {
            fresh(null);
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(asistan, "msustur", "Ali", "1sa");
            contains(asistan.take(), "Rehber tarafından işlem gördü");
            eq(mutes(ali).size(), 1);
        });
        test("Aynı anda 10 yetkili /sustur → tek mute", () -> {
            fresh(null);
            simultaneously(10, "sustur", "Ali", "kufur");
            eq(mutes(ali).size(), 1);
        });
        test("Kilit kapalı olsa bile aynı anda 10 /sustur → tek mute (veritabanı sırası)", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "yok"));
            simultaneously(10, "sustur", "Ali", "hakaret");
            eq(mutes(ali).size(), 1);
        });
        test("Çevrimdışı oyuncuya aynı anda 10 /sustur (kilit kapalı) → tek mute", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "yok"));
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            quit(veli);
            simultaneously(10, "sustur", "Veli", "kufur");
            eq(mutes(veli).size(), 1);
        });
        test("Kilit süresi geçse de susturulmuş oyuncuya yeni ceza atılmaz", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "1sn"));
            cmd(rehber, "sustur", "Ali", "kufur");
            Thread.sleep(1100);
            ali.take();
            cmd(rehber2, "sustur", "Ali", "hakaret");
            contains(rehber2.take(), "Ali zaten susturulmuş, yeni ceza uygulanmadı. Kalan: 3 saat 59 dakika (Küfür, Rehber)");
            eq(mutes(ali).size(), 1);
            notContains(ali.take(), "Susturuldunuz!");
        });
        test("Reddedilen girişim kilidi almaz: sonraki yetkili 'zaten susturulmuş' görür", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "1sn"));
            cmd(rehber, "sustur", "Ali", "kufur");
            Thread.sleep(1100);
            cmd(rehber2, "sustur", "Ali", "hakaret");   // reddedilir, kilidi geri verir
            cmd(asistan, "msustur", "Ali", "1g");
            List<String> m = asistan.take();
            contains(m, "Ali zaten susturulmuş, yeni ceza uygulanmadı");
            notContains(m, "işlem gördü");
        });
        test("Susturulmuş oyuncuya /msustur reddedilir", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "yok"));
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(asistan, "msustur", "Ali", "1g");
            contains(asistan.take(), "Ali zaten susturulmuş, yeni ceza uygulanmadı");
            eq(mutes(ali).size(), 1);
        });
        test("Susturulmuş oyuncuya 'önce uyarı' sebebi (spam) uyarı da kaydetmez", () -> {
            fresh(c -> put(c, "genel.islem-bekleme-suresi", "yok"));
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(rehber2, "sustur", "Ali", "spam");
            contains(rehber2.take(), "zaten susturulmuş");
            eq(all(ali).size(), 1);
        });
        test("/susturkaldir kilidi kaldırır: hatalı ceza hemen düzeltilebilir", () -> {
            fresh(null);
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(asistan, "susturkaldir", "Ali");
            cmd(rehber2, "sustur", "Ali", "hakaret");
            contains(rehber2.take(), "Ali susturuldu: 4 saat (Hakaret)"); // kaldırılan küfür varsayılan olarak tekrar hesabında sayılır
        });
        test("/uyarikaldir kilidi kaldırır", () -> {
            fresh(null);
            cmd(rehber, "uyar", "Ali", "kufur");
            cmd(asistan, "uyarikaldir", "Ali");
            cmd(rehber2, "uyar", "Ali", "hakaret");
            contains(rehber2.take(), "Ali uyarıldı: Hakaret (1/2)");
        });
        test("Kilit oyuncuya özeldir: başka oyuncuya hemen işlem yapılabilir", () -> {
            fresh(null);
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            cmd(rehber, "sustur", "Ali", "kufur");
            cmd(rehber, "sustur", "Veli", "kufur");
            eq(mutes(veli).size(), 1);
        });
        test("Ayar: islem-bekleme-suresi 'yok' kapatır, '2dk' değiştirir; aktif-susturmada 'uzat' okunur", () -> {
            Map<String, Object> c = TestData.config();
            put(c, "genel.islem-bekleme-suresi", "yok");
            eq(UnitTests.settings(c, TestData.reasons(), null).actionCooldown, 0L);
            put(c, "genel.islem-bekleme-suresi", "2dk");
            put(c, "genel.aktif-susturmada", "uzat");
            Settings s = UnitTests.settings(c, TestData.reasons(), null);
            eq(s.actionCooldown, 2 * MIN);
            eq(s.activeMuteMode, Settings.ActiveMuteMode.UZAT);
        });
    }
}
