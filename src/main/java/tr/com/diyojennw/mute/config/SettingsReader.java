package tr.com.diyojennw.mute.config;

import tr.com.diyojennw.mute.config.Settings.ActiveMuteMode;
import tr.com.diyojennw.mute.model.Category;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.RepeatRule;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.util.Text;

import org.bukkit.configuration.ConfigurationSection;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** YAML dosyalarını okur, ad çakışmalarını doğrular ve ayarları yayına hazırlar. */
final class SettingsReader {
    private static final long DEFAULT_FORGET_MILLIS = Duration.ofDays(7).toMillis();
    private static final long DEFAULT_ACTION_COOLDOWN_MILLIS = Duration.ofSeconds(30).toMillis();
    private static final long DEFAULT_MESSAGE_COOLDOWN_MILLIS = Duration.ofSeconds(3).toMillis();
    private static final long DEFAULT_PLAYTIME_MILLIS = Duration.ofHours(3).toMillis();
    private static final int DEFAULT_WARNING_THRESHOLD = 2;
    private static final int TICKS_PER_SECOND = 20;

    private final Map<String, Category> categories = new LinkedHashMap<>();
    private final Map<String, Reason> reasonLookup = new HashMap<>();
    private final Map<String, WarnReason> warnReasons = new LinkedHashMap<>();
    private final Map<String, WarnReason> warnLookup = new HashMap<>();
    private final List<String> errors = new ArrayList<>();

    Settings read(ConfigurationSection config, ConfigurationSection reasonsFile, ConfigurationSection warnsFile, Logger log) {
        Settings.General general = readGeneral(config);
        Text.configureDurationNames(
                config.getString("zaman-birimleri.gun", "gün"), config.getString("zaman-birimleri.saat", "saat"),
                config.getString("zaman-birimleri.dakika", "dakika"), config.getString("zaman-birimleri.saniye", "saniye"),
                config.getString("zaman-birimleri.sinirsiz", "Sınırsız"));
        Map<String, Long> manualLimits = readManualLimits(config.getConfigurationSection("msustur-limitleri"));
        // Uyarıların bağlandığı susturma sebepleri önce okunmalı.
        loadCategories(reasonsFile.getConfigurationSection("kategoriler"), general.forgetAfter());
        Settings.Warnings warnings = readWarnings(config);
        loadWarnReasons(warnsFile == null ? null : warnsFile.getConfigurationSection("sebepler"));

        errors.forEach(error -> log.warning("[Ayar hatası] " + error));
        return new Settings(new Messages(config), general, warnings, categories, reasonLookup, manualLimits,
                warnReasons, warnLookup, !errors.isEmpty());
    }

    private Settings.General readGeneral(ConfigurationSection config) {
        long forget = durationOr(config.getString("genel.unutma-suresi", "7g"),
                DEFAULT_FORGET_MILLIS, "genel.unutma-suresi", errors);
        ActiveMuteMode mode = Text.fold(config.getString("genel.aktif-susturmada", "engelle")).equals("uzat")
                ? ActiveMuteMode.EXTEND : ActiveMuteMode.BLOCK;
        long actionCooldown = readCooldown(config, "genel.islem-bekleme-suresi", "30sn", DEFAULT_ACTION_COOLDOWN_MILLIS, errors);
        long messageCooldown = readCooldown(config, "genel.susturulmus-mesaj-bekleme", "3sn", DEFAULT_MESSAGE_COOLDOWN_MILLIS, errors);
        boolean countRemoved = config.getBoolean("genel.kaldirilan-ceza-sayilsin", true);
        boolean notifyOnJoin = config.getBoolean("genel.giriste-bildir", true);
        boolean broadcast = config.getBoolean("genel.herkese-duyur", true);
        int historyPageSize = Math.max(1, (int) config.getLong("genel.gecmis-sayfa-boyutu", 8));
        String dateFormat = config.getString("genel.tarih-formati", "dd.MM.yyyy HH:mm");
        Set<String> blockedCommands = new HashSet<>();
        for (String command : config.getStringList("genel.engellenen-komutlar")) {
            blockedCommands.add(command.toLowerCase(Locale.ROOT));
        }
        return new Settings.General(forget == Text.PERMANENT ? 0 : forget, mode, actionCooldown, messageCooldown,
                countRemoved, notifyOnJoin, broadcast, blockedCommands, historyPageSize, dateFormat);
    }

    private Map<String, Long> readManualLimits(ConfigurationSection limits) {
        Map<String, Long> manualLimits = new LinkedHashMap<>();
        if (limits != null) {
            for (String rank : limits.getKeys(false)) {
                Long limit = Text.parseDuration(limits.getString(rank));
                if (limit == null) errors.add("msustur-limitleri." + rank + ": geçersiz süre");
                else manualLimits.put(rank.toLowerCase(Locale.ROOT), limit);
            }
        }
        return manualLimits;
    }

    private Settings.Warnings readWarnings(ConfigurationSection config) {
        String path = "uyari-sistemi.";
        long forget = durationOr(config.getString(path + "unutma-suresi", "7g"),
                DEFAULT_FORGET_MILLIS, path + "unutma-suresi", errors);
        Screen warnScreen = readScreen(config, path + "ekran", "<red><bold>⚠ UYARI ⚠", "<white><sebep>", "minecraft:entity.villager.no");
        Screen muteScreen = readScreen(config, path + "mute-ekrani", "<dark_red><bold>SUSTURULDUN",
                "<white><sebep> <gray>- <red><sure>", "minecraft:block.anvil.land");
        boolean protection = config.getBoolean(path + "yeni-oyuncu-korumasi.acik", true);
        Long playtime = Text.parseDuration(config.getString(path + "yeni-oyuncu-korumasi.oynama-suresi", "3sa"));
        if (playtime == null || playtime == Text.PERMANENT) {
            errors.add(path + "yeni-oyuncu-korumasi.oynama-suresi: geçersiz süre");
            playtime = DEFAULT_PLAYTIME_MILLIS;
        }
        Set<String> exclusions = new HashSet<>();
        for (String key : config.getStringList(path + "yeni-oyuncu-korumasi.haric-sebepler")) {
            exclusions.add(Text.key(key));
        }
        return new Settings.Warnings(forget == Text.PERMANENT ? 0 : forget, warnScreen, muteScreen,
                protection, playtime, exclusions);
    }

    private static Screen readScreen(ConfigurationSection c, String path, String title, String subtitle, String sound) {
        return new Screen(c.getString(path + ".baslik", title), c.getString(path + ".alt-baslik", subtitle),
                c.getString(path + ".alt-baslik-mesajsiz", "<yellow><sebep>"),
                (int) (c.getDouble(path + ".giris", 0.5) * TICKS_PER_SECOND), (int) (c.getDouble(path + ".kalma", 5) * TICKS_PER_SECOND), (int) (c.getDouble(path + ".cikis", 1) * TICKS_PER_SECOND),
                c.getString(path + ".ses", sound), (float) c.getDouble(path + ".ses-seviyesi", 1.0), (float) c.getDouble(path + ".ses-perdesi", 1.0));
    }

    private void loadWarnReasons(ConfigurationSection root) {
        if (root == null) {
            errors.add("uyarilar.yml içinde 'sebepler' bölümü yok, /uyar kullanılamaz");
            return;
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection r = root.getConfigurationSection(key);
            if (r == null) continue;
            String path = "uyarilar.yml > sebepler." + key;

            String mute = r.getString("mute-sebebi", "yok");
            String muteKey = null;
            if (!Text.fold(mute).equals("yok")) {
                Reason linked = reasonLookup.get(Text.compact(mute));
                if (linked == null) errors.add(path + ".mute-sebebi: '" + mute + "' diye bir mute sebebi yok, otomatik mute kapatıldı");
                else muteKey = linked.key();
            }
            int threshold = (int) r.getLong("mute-icin-uyari", DEFAULT_WARNING_THRESHOLD);
            if (threshold < 0) {
                errors.add(path + ".mute-icin-uyari: negatif olamaz, 2 kullanıldı");
                threshold = DEFAULT_WARNING_THRESHOLD;
            }
            String permission = r.getString("yetki", "");
            WarnReason reason = new WarnReason(key, r.getString("isim", key), muteKey, threshold, r.getString("mesaj", ""),
                    permission == null || permission.isBlank() ? null : permission.trim(), List.copyOf(r.getStringList("takma-adlar")));

            if (warnLookup.containsKey(Text.compact(key))) {
                errors.add(path + ": '" + key + "' adı başka bir uyarı sebebiyle çakışıyor, atlandı");
                continue;
            }
            for (String name : concat(key, Messages.plain(Messages.configText(reason.name())), reason.aliases())) {
                WarnReason existing = warnLookup.putIfAbsent(Text.compact(name), reason);
                if (existing != null && existing != reason) errors.add(path + ": '" + name + "' adı '" + existing.key() + "' uyarısında da kullanılıyor");
            }
            warnReasons.put(key, reason);
        }
    }

    private static List<String> concat(String a, String b, List<String> rest) {
        List<String> all = new ArrayList<>(List.of(a, b));
        all.addAll(rest);
        return all;
    }

    private void loadCategories(ConfigurationSection root, long defaultForget) {
        if (root == null) {
            errors.add("sebepler.yml içinde 'kategoriler' bölümü yok");
            return;
        }
        for (String catKey : root.getKeys(false)) {
            ConfigurationSection c = root.getConfigurationSection(catKey);
            if (c == null) continue;
            String path = "kategoriler." + catKey;

            long forget = defaultForget;
            if (c.contains("unutma-suresi")) {
                forget = durationOr(c.getString("unutma-suresi"), forget, path + ".unutma-suresi", errors);
                if (forget == Text.PERMANENT) forget = 0;
            }
            double weight = Math.max(0, c.getDouble("farkli-sebep-etkisi", 1.0));

            Map<String, Reason> reasons = new LinkedHashMap<>();
            ConfigurationSection rs = c.getConfigurationSection("sebepler");
            if (rs != null) {
                for (String reasonKey : rs.getKeys(false)) {
                    ConfigurationSection r = rs.getConfigurationSection(reasonKey);
                    Reason reason = r == null ? null : readReason(catKey, reasonKey, r, path + ".sebepler." + reasonKey);
                    if (reason != null) reasons.put(reasonKey, reason);
                }
            }
            categories.put(catKey, new Category(catKey, c.getString("isim", catKey), forget, weight, Collections.unmodifiableMap(reasons)));
        }
    }

    private Reason readReason(String catKey, String key, ConfigurationSection r, String path) {
        Long duration = Text.parseDuration(r.getString("sure"));
        if (duration == null) {
            errors.add(path + ".sure: geçersiz veya eksik süre, sebep atlandı");
            return null;
        }
        RepeatRule repeat = RepeatRule.parse(r.getString("tekrar", "yok"));
        if (repeat == null) {
            errors.add(path + ".tekrar: geçersiz değer (örn: x2, +1sa, yok), artış kapatıldı");
            repeat = RepeatRule.NONE;
        }
        long max = 0;
        if (r.contains("maksimum")) {
            Long m = Text.parseDuration(r.getString("maksimum"));
            if (m == null) errors.add(path + ".maksimum: geçersiz süre, yok sayıldı");
            else if (m != Text.PERMANENT) max = m;
        }
        String permission = r.getString("yetki", "");
        Reason reason = new Reason(key, r.getString("isim", key), catKey, duration, repeat, max,
                r.getBoolean("once-uyari", false), permission == null || permission.isBlank() ? null : permission.trim(),
                List.copyOf(r.getStringList("takma-adlar")));

        if (reasonLookup.containsKey(Text.compact(key))) {
            errors.add(path + ": '" + key + "' adı başka bir sebeple çakışıyor, sebep atlandı");
            return null;
        }
        register(key, reason, path);
        register(Messages.plain(Messages.configText(reason.name())), reason, path);
        for (String alias : reason.aliases()) register(alias, reason, path);
        return reason;
    }

    private void register(String name, Reason reason, String path) {
        Reason existing = reasonLookup.putIfAbsent(Text.compact(name), reason);
        if (existing != null && existing != reason) errors.add(path + ": '" + name + "' adı '" + existing.key() + "' sebebinde de kullanılıyor");
    }

    /** "30sn" → ms; "yok" veya "0" → 0 (kapalı). */
    private static long readCooldown(ConfigurationSection config, String path, String defaultValue, long fallback, List<String> errors) {
        String raw = config.getString(path, defaultValue);
        String v = raw == null ? "" : Text.fold(raw);
        if (v.equals("yok") || v.equals("0")) return 0;
        long value = durationOr(raw, fallback, path, errors);
        return value == Text.PERMANENT ? 0 : value;
    }

    private static long durationOr(String raw, long fallback, String path, List<String> errors) {
        Long value = Text.parseDuration(raw);
        if (value == null) {
            errors.add(path + ": geçersiz süre '" + raw + "'");
            return fallback;
        }
        return value;
    }
}
