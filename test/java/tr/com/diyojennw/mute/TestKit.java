package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.listener.ChatGuard;
import tr.com.diyojennw.mute.model.Punishment;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** Test yardımcıları: mini test koşucusu, sahte oyuncular ve eklentiyi sunucusuz başlatma. */
final class TestKit {

    static final long SEC = 1000, MIN = 60 * SEC, HOUR = 60 * MIN, DAY = 24 * HOUR;

    // ===================== Mini test koşucusu =====================

    interface Body { void run() throws Exception; }

    record Outcome(String id, String group, String name, boolean ok, String error) {}

    static final List<Outcome> RESULTS = new ArrayList<>();
    private static String group = "";
    private static int counter;

    static void group(String name) {
        group = name;
        System.out.println("\n== " + name + " ==");
    }

    static void test(String name, Body body) {
        String id = String.format("T%03d", ++counter);
        String error = null;
        try {
            body.run();
        } catch (AssertionError e) {
            error = e.getMessage();
        } catch (Throwable t) {
            error = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
        RESULTS.add(new Outcome(id, group, name, error == null, error));
        System.out.println((error == null ? "  ✓ " : "  ✗ ") + id + " " + name + (error == null ? "" : "\n        → " + error));
    }

    static void eq(Object actual, Object expected) {
        if (!Objects.equals(actual, expected)) throw new AssertionError("beklenen: " + expected + " | gelen: " + actual);
    }

    static void yes(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
    }

    /** Mesajı düz metin olarak, satır satır kaydeder (oyuncunun sohbette gördüğü gibi). */
    static void record(List<String> into, Component message) {
        into.addAll(List.of(Messages.plain(message).split("\n")));
    }

    static void contains(List<String> messages, String expected) {
        for (String m : messages) if (m.contains(expected)) return;
        throw new AssertionError("'" + expected + "' içeren mesaj yok. Gelenler: " + messages);
    }

    static void notContains(List<String> messages, String unexpected) {
        for (String m : messages) if (m.contains(unexpected)) throw new AssertionError("'" + unexpected + "' gelmemeliydi: " + m);
    }

    // ===================== Sahte oyuncu / konsol =====================

    static final class TestPlayer implements Player {
        final String name;
        final UUID uuid;
        final Set<String> perms = new HashSet<>();
        final List<String> messages = Collections.synchronizedList(new ArrayList<>());
        final List<String> titles = Collections.synchronizedList(new ArrayList<>());   // "başlık | alt başlık"
        final List<String> sounds = Collections.synchronizedList(new ArrayList<>());
        final TestScheduler scheduler = new TestScheduler();
        long playTicks = 100 * 72_000L; // varsayılan: 100 saat oynamış (yeni oyuncu koruması devreye girmez)

        TestPlayer(String name, String... perms) {
            this.name = name;
            this.uuid = UUID.nameUUIDFromBytes(("test:" + name).getBytes());
            this.perms.addAll(List.of(perms));
        }

        public UUID getUniqueId() { return uuid; }
        public String getName() { return name; }
        public boolean hasPermission(String p) { return perms.contains(p); }
        final List<Component> components = Collections.synchronizedList(new ArrayList<>()); // biçimli hâli (renk testleri için)
        final List<Title> titleObjects = Collections.synchronizedList(new ArrayList<>());
        @Override public void sendMessage(Component m) { components.add(m); record(messages, m); }
        @Override public void showTitle(Title title) {
            titleObjects.add(title);
            titles.add(Messages.plain(title.title()) + " | " + Messages.plain(title.subtitle()));
        }
        @Override public void playSound(org.bukkit.entity.Entity e, String sound, float volume, float pitch) { sounds.add(sound); }
        public io.papermc.paper.threadedregions.scheduler.EntityScheduler getScheduler() { return scheduler; }
        public int getStatistic(org.bukkit.Statistic statistic) { return (int) Math.min(Integer.MAX_VALUE, playTicks); }

        List<String> take() {
            List<String> copy = new ArrayList<>(messages);
            messages.clear();
            return copy;
        }
    }

    static final class Console implements CommandSender {
        final List<String> messages = Collections.synchronizedList(new ArrayList<>());
        public boolean hasPermission(String p) { return true; }
        public String getName() { return "CONSOLE"; }
        @Override public void sendMessage(Component m) { record(messages, m); }
    }

    /** Sunucunun önbelleğindeki çevrimdışı oyuncu kaydı. */
    record Offline(UUID getUniqueId, String getName, long playTicks) implements OfflinePlayer {
        public int getStatistic(org.bukkit.Statistic statistic) { return (int) Math.min(Integer.MAX_VALUE, playTicks); }
    }

    /** Folia'nın oyuncu zamanlayıcısının test sürümü: işi hemen çalıştırır, çağrıları sayar. */
    static final class TestScheduler implements io.papermc.paper.threadedregions.scheduler.EntityScheduler {
        int runs, delayedRuns;
        long lastDelay;
        public io.papermc.paper.threadedregions.scheduler.ScheduledTask run(org.bukkit.plugin.Plugin p,
                java.util.function.Consumer<io.papermc.paper.threadedregions.scheduler.ScheduledTask> task, Runnable retired) {
            runs++;
            task.accept(null);
            return null;
        }
        public io.papermc.paper.threadedregions.scheduler.ScheduledTask runDelayed(org.bukkit.plugin.Plugin p,
                java.util.function.Consumer<io.papermc.paper.threadedregions.scheduler.ScheduledTask> task, Runnable retired, long delay) {
            delayedRuns++;
            lastDelay = delay;
            task.accept(null);
            return null;
        }
    }

    // Hazır rütbeler (README'deki önerilen izinler)
    static TestPlayer oyuncu(String name) { return new TestPlayer(name); }
    static TestPlayer rehber(String name) { return new TestPlayer(name, "diyojenmute.sustur", "diyojenmute.uyar", "diyojenmute.gecmis", "diyojenmute.bildirim"); }
    static TestPlayer asistan(String name) {
        TestPlayer p = rehber(name);
        p.perms.addAll(List.of("diyojenmute.msustur", "diyojenmute.kaldir", "diyojenmute.uyarikaldir", "diyojenmute.msustur.limit.asistan"));
        return p;
    }
    static TestPlayer admin(String name) {
        TestPlayer p = asistan(name);
        p.perms.addAll(List.of("diyojenmute.admin", "diyojenmute.msustur.limit.moderator", "diyojenmute.msustur.limit.admin", "diyojenmute.muaf"));
        return p;
    }

    // ===================== Eklentiyi başlatma =====================

    static DiyojenMute plugin;

    /** Gerçek config.yml/sebepler.yml ile (isteğe bağlı değişikliklerle) eklentiyi açar. */
    static DiyojenMute start(Consumer<Map<String, Object>> configEdit, Consumer<Map<String, Object>> reasonsEdit) throws Exception {
        return start(configEdit, reasonsEdit, null);
    }

    static DiyojenMute start(Consumer<Map<String, Object>> configEdit, Consumer<Map<String, Object>> reasonsEdit,
                             Consumer<Map<String, Object>> warnsEdit) throws Exception {
        if (plugin != null) plugin.onDisable();
        Bukkit.reset();
        JavaPlugin.LOG.clear();
        File dir = Files.createTempDirectory("diyojenmute-test").toFile();
        YamlConfiguration.RESOURCES.put("config.yml", TestData.config());
        YamlConfiguration.RESOURCES.put("sebepler.yml", TestData.reasons());
        YamlConfiguration.RESOURCES.put("uyarilar.yml", TestData.warns());
        if (configEdit != null) {
            Map<String, Object> c = TestData.config();
            configEdit.accept(c);
            YamlConfiguration.FILES.put(new File(dir, "config.yml").getAbsolutePath(), c);
        }
        if (reasonsEdit != null) {
            Map<String, Object> r = TestData.reasons();
            reasonsEdit.accept(r);
            YamlConfiguration.FILES.put(new File(dir, "sebepler.yml").getAbsolutePath(), r);
        }
        if (warnsEdit != null) {
            Map<String, Object> w = TestData.warns();
            warnsEdit.accept(w);
            YamlConfiguration.FILES.put(new File(dir, "uyarilar.yml").getAbsolutePath(), w);
        }
        JavaPlugin.nextDataFolder = dir;
        plugin = new DiyojenMute();
        plugin.onEnable();
        return plugin;
    }

    static DiyojenMute start() throws Exception {
        return start(null, null);
    }

    /** İç içe Map'te "a.b.c" yoluna değer koyar (null → siler). */
    @SuppressWarnings("unchecked")
    static void put(Map<String, Object> root, String path, Object value) {
        String[] parts = path.split("\\.");
        Map<String, Object> cur = root;
        for (int i = 0; i < parts.length - 1; i++) cur = (Map<String, Object>) cur.computeIfAbsent(parts[i], k -> new LinkedHashMap<String, Object>());
        if (value == null) cur.remove(parts[parts.length - 1]);
        else cur.put(parts[parts.length - 1], value);
    }

    /** Veritabanı kuyruğundaki tüm işlerin bitmesini bekler. */
    static void flush() throws Exception {
        plugin.service().run(() -> null).get(10, TimeUnit.SECONDS);
    }

    /** Komutu çalıştırır ve asenkron kısmının bitmesini bekler. */
    static void cmd(CommandSender sender, String command, String... args) throws Exception {
        PluginCommand pc = plugin.getCommand(command);
        pc.executor.onCommand(sender, pc, command, args);
        flush();
    }

    static List<String> tab(CommandSender sender, String command, String... args) {
        PluginCommand pc = plugin.getCommand(command);
        return pc.completer.onTabComplete(sender, pc, command, args);
    }

    static ChatGuard guard() {
        return (ChatGuard) Bukkit.PLUGIN_MANAGER.listeners.get(0);
    }

    /** Oyuncuyu sunucuya sokar (giriş öncesi yükleme + giriş olayı). */
    static void join(TestPlayer p) {
        guard().onPreLogin(new AsyncPlayerPreLoginEvent(p.getUniqueId(), p.getName(), AsyncPlayerPreLoginEvent.Result.ALLOWED));
        Bukkit.ONLINE.add(p);
        Bukkit.OFFLINE_CACHE.put(p.getName().toLowerCase(Locale.ROOT), new Offline(p.getUniqueId(), p.getName(), p.playTicks));
        guard().onJoin(new PlayerJoinEvent(p));
    }

    static void quit(TestPlayer p) {
        Bukkit.ONLINE.remove(p);
        guard().onQuit(new PlayerQuitEvent(p));
    }

    /** Geçmiş tarihli bir kayıt ekler (süresi dolmuş ceza senaryoları için). */
    static Punishment insert(UUID player, String name, Punishment.Type type, String reason, String category, long start, long end) throws Exception {
        return plugin.service().run(() -> plugin.service().save(new Punishment(0, player, name, type, reason, category, reason, "Test", "", start, end, null, 0, true)))
                .get(10, TimeUnit.SECONDS);
    }

    static List<Punishment> history(UUID player) throws Exception {
        return plugin.service().run(() -> plugin.service().history(player)).get(10, TimeUnit.SECONDS);
    }

    static Map<String, Object> warnsFileData() {
        return YamlConfiguration.FILES.get(plugin.warnsFile().getAbsolutePath());
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> reasonsFileData() {
        return YamlConfiguration.FILES.get(plugin.reasonsFile().getAbsolutePath());
    }

    static void joinAndClear(TestPlayer... players) {
        for (TestPlayer player : players) join(player);
        for (TestPlayer player : players) player.take();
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

    static void assertStyle(List<Component> messages, String text, Predicate<Style> expected) {
        yes(messages.stream().anyMatch(message -> hasStyle(message, Style.empty(), text, expected)),
                "'" + text + "' beklenen biçimle bulunamadı");
    }

    private static boolean hasStyle(Component component, Style parent, String text, Predicate<Style> expected) {
        Style style = component.style().merge(parent, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (component instanceof TextComponent part && part.content().contains(text) && expected.test(style)) return true;
        return component.children().stream().anyMatch(child -> hasStyle(child, style, text, expected));
    }

    static Settings settings(Map<String, Object> config, Map<String, Object> reasons, List<String> errors) {
        return settings(config, reasons, TestData.warns(), errors);
    }

    static Settings settings(Map<String, Object> config, Map<String, Object> reasons, Map<String, Object> warns, List<String> errors) {
        Logger log = Logger.getLogger("unit-" + System.nanoTime());
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            public void publish(LogRecord r) { if (errors != null) errors.add(r.getMessage()); }
            public void flush() {}
            public void close() {}
        });
        return Settings.load(new YamlConfiguration(config), new YamlConfiguration(reasons), new YamlConfiguration(warns), log);
    }

    static Settings defaults() {
        return settings(TestData.config(), TestData.reasons(), null);
    }
}
