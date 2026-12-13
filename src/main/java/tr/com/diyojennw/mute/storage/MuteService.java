package tr.com.diyojennw.mute.storage;

import tr.com.diyojennw.mute.model.Punishment;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ceza verisinin tek giriş noktası.
 *
 * <p><b>Folia uyumu:</b> Bütün veritabanı işleri tek bir arka plan iş parçacığında sırayla yapılır,
 * Bukkit/Folia zamanlayıcısı hiç kullanılmaz. Çevrimiçi oyuncuların geçmişi bellekte (değişmez listeler)
 * tutulur; sohbet kontrolü herhangi bir bölge iş parçacığından kilitsiz okunabilir.
 */
public final class MuteService {

    private final Storage storage;
    private final Logger log;
    private final Map<UUID, List<Punishment>> onlineCache = new ConcurrentHashMap<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DiyojenMute-Veritabani");
        t.setDaemon(true);
        return t;
    });

    public MuteService(Storage storage, Logger log) {
        this.storage = storage;
        this.log = log;
    }

    /** İşi veritabanı iş parçacığında çalıştırır. Hata olursa konsola yazar ve future'ı hatalı tamamlar. */
    public <T> CompletableFuture<T> run(Callable<T> task) {
        CompletableFuture<T> future = new CompletableFuture<>();
        worker.execute(() -> {
            try {
                future.complete(task.call());
            } catch (Throwable t) {
                log.log(Level.SEVERE, "Ceza işlemi başarısız", t);
                future.completeExceptionally(t);
            }
        });
        return future;
    }

    // ---------- Herhangi bir iş parçacığından çağrılabilir ----------

    /** Çevrimiçi oyuncunun aktif susturması (bitişi en geç olan). Sohbet kontrolünde kullanılır. */
    public Optional<Punishment> activeMute(UUID player, long now) {
        return activeMute(onlineCache.getOrDefault(player, List.of()), now);
    }

    public static Optional<Punishment> activeMute(List<Punishment> history, long now) {
        return history.stream().filter(p -> p.isActiveMute(now)).max(Comparator.comparingLong(Punishment::effectiveEnd));
    }

    /** Oyuncu girerken geçmişini önbelleğe alır (giriş öncesi asenkron olaydan çağrılır, bekler). */
    public void loadOnline(UUID player) {
        try {
            loadOnlineAsync(player).get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warning("Oyuncu ceza geçmişi yüklenemedi: " + player + " (" + e.getMessage() + ")");
        }
    }

    /** Geçmişi arka planda önbelleğe alır (eklenti sunucu açıkken yüklendiğinde içerideki oyuncular için). */
    public CompletableFuture<List<Punishment>> loadOnlineAsync(UUID player) {
        return run(() -> onlineCache.put(player, List.copyOf(storage.load(player))));
    }

    public void unloadOnline(UUID player) {
        onlineCache.remove(player);
    }

    // ---------- Yalnızca run(...) içinden çağrılmalı ----------

    public List<Punishment> history(UUID player) throws SQLException {
        List<Punishment> cached = onlineCache.get(player);
        return cached != null ? cached : storage.load(player);
    }

    public Punishment save(Punishment p) throws SQLException {
        Punishment saved = storage.insert(p);
        updateCache(saved.player(), list -> list.add(saved));
        return saved;
    }

    public void markRemoved(Punishment p, String by, long at) throws SQLException {
        storage.markRemoved(p.id(), by, at);
        updateCache(p.player(), list -> list.replaceAll(x -> x.id() == p.id() ? x.withRemoval(by, at) : x));
    }

    public void markSeen(Punishment p) throws SQLException {
        storage.markSeen(p.id());
        updateCache(p.player(), list -> list.replaceAll(x -> x.id() == p.id() ? x.asSeen() : x));
    }

    /** Çevrimiçi oyuncunun önbellekteki geçmişi (yoksa boş). Herhangi bir iş parçacığından okunabilir. */
    public List<Punishment> cached(UUID player) {
        return onlineCache.getOrDefault(player, List.of());
    }

    public Optional<Punishment> deleteRecord(long id) throws SQLException {
        Optional<Punishment> record = storage.byId(id);
        if (record.isPresent()) {
            storage.delete(id);
            updateCache(record.get().player(), list -> list.removeIf(x -> x.id() == id));
        }
        return record;
    }

    private void updateCache(UUID player, java.util.function.Consumer<List<Punishment>> change) {
        onlineCache.computeIfPresent(player, (k, old) -> {
            List<Punishment> copy = new ArrayList<>(old);
            change.accept(copy);
            return List.copyOf(copy);
        });
    }

    public void shutdown() {
        worker.shutdown();
        try {
            worker.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        storage.close();
    }
}
