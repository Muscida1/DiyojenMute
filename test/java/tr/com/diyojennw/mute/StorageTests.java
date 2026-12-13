package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Punishment.Type;
import tr.com.diyojennw.mute.storage.MuteService;
import tr.com.diyojennw.mute.storage.Storage;
import tr.com.diyojennw.mute.util.Text;

import java.io.File;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

import static tr.com.diyojennw.mute.TestKit.*;

/** SQLite kayıtları, önbellek ve şema geçişi. */
final class StorageTests {

    private StorageTests() {}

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

    static void migrationTests() throws Exception {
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
