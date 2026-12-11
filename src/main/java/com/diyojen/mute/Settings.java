package com.diyojen.mute;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.logging.Logger;

/**
 * config.yml ve sebepler.yml'nin okunmuş, değişmez hali.
 * Yenilemede yeni bir Settings oluşturulup eskisinin yerine konur.
 */
final class Settings {

    /** Tekrar artışı: "x2" (çarpan), "+1sa" (ekleme) veya "yok". */
    record Rule(Kind kind, double value) {
        enum Kind { NONE, MULTIPLY, ADD }

        static final Rule NONE = new Rule(Kind.NONE, 0);

        static Rule parse(String raw) {
            if (raw == null) return NONE;
            String s = Text.fold(raw).replace(" ", "");
            if (s.isEmpty() || s.equals("yok") || s.equals("0")) return NONE;
            try {
                if (s.startsWith("x") || s.startsWith("*")) {
                    double factor = Double.parseDouble(s.substring(1).replace(',', '.'));
                    return factor >= 1 ? new Rule(Kind.MULTIPLY, factor) : null;
                }
            } catch (NumberFormatException e) {
                return null;
            }
            if (s.startsWith("+")) {
                Long add = Text.parseDuration(s.substring(1));
                return (add != null && add > 0) ? new Rule(Kind.ADD, add) : null;
            }
            return null;
        }

        /** Temel süreye "times" kadar tekrar uygular. */
        long apply(long base, double times) {
            return switch (kind) {
                case NONE -> base;
                case MULTIPLY -> Math.round(base * Math.pow(value, times));
                case ADD -> Math.round(base + value * times);
            };
        }

        String describe() {
            return switch (kind) {
                case NONE -> "yok";
                case MULTIPLY -> "x" + (value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value));
                case ADD -> "+" + Text.formatDuration((long) value);
            };
        }
    }

    record Reason(String key, String name, String categoryKey, long duration, Rule repeat,
                  long max, boolean warnFirst, String permission, List<String> aliases) {
        boolean permanent() { return duration == Text.PERMANENT; }
    }

    record Category(String key, String name, long forgetAfter, double otherReasonWeight, Map<String, Reason> reasons) {}

    /**
     * /uyar sebebi (uyarilar.yml).
     *
     * @param muteReasonKey sınır dolunca uygulanacak mute sebebi (sebepler.yml), null ise hiç mute atılmaz
     * @param threshold     kaçıncı uyarıda mute atılacağı (bu uyarı dahil), 0 ise hiç
     */
    record WarnReason(String key, String name, String muteReasonKey, int threshold, String message,
                      String permission, List<String> aliases) {
        boolean mutes() { return muteReasonKey != null && threshold > 0; }
    }

    /** Oyuncunun ekranında gösterilen başlık + ses. */
    record Screen(String title, String subtitle, String subtitleNoMessage, int fadeIn, int stay, int fadeOut,
                  String sound, float volume, float pitch) {}

    enum ActiveMuteMode { UZAT, ENGELLE }

    // ---- Okunan değerler ----
    final Map<String, Category> categories = new LinkedHashMap<>();
    private final Map<String, Reason> reasonLookup = new HashMap<>(); // compact(anahtar/isim/takma ad) → sebep
    private final Map<String, Long> manualLimits = new LinkedHashMap<>();
    final Map<String, WarnReason> warnReasons = new LinkedHashMap<>();
    private final Map<String, WarnReason> warnLookup = new HashMap<>();
    private final ConfigurationSection config;

    final long forgetAfter;
    final ActiveMuteMode activeMuteMode;
    /** Bir oyuncuya işlem yapıldıktan sonra başka işlem yapılamayan süre (0 = kapalı). */
    final long actionCooldown;
    final boolean countRemoved, notifyOnJoin, broadcast;
    final Set<String> blockedCommands = new HashSet<>();
    final int historyPageSize;
    final String dateFormat;
    // Uyarı sistemi (config.yml > uyari-sistemi)
    final long warnForget;
    final Screen warnScreen, muteScreen;
    final boolean newPlayerProtection;
    final long newPlayerPlaytime;
    final Set<String> newPlayerExcluded = new HashSet<>();

    final boolean hadErrors;

    private Settings(ConfigurationSection config, ConfigurationSection reasonsFile, ConfigurationSection warnsFile, Logger log) {
        this.config = config;
        List<String> errors = new ArrayList<>();

        long forget = durationOr(config.getString("genel.unutma-suresi", "7g"), 7L * 86_400_000, "genel.unutma-suresi", errors);
        this.forgetAfter = forget == Text.PERMANENT ? 0 : forget;
        this.activeMuteMode = Text.fold(config.getString("genel.aktif-susturmada", "engelle")).equals("uzat") ? ActiveMuteMode.UZAT : ActiveMuteMode.ENGELLE;
        this.actionCooldown = readCooldown(config.getString("genel.islem-bekleme-suresi", "30sn"), errors);
        this.countRemoved = config.getBoolean("genel.kaldirilan-ceza-sayilsin", true);
        this.notifyOnJoin = config.getBoolean("genel.giriste-bildir", true);
        this.broadcast = config.getBoolean("genel.herkese-duyur", false);
        this.historyPageSize = Math.max(1, (int) config.getLong("genel.gecmis-sayfa-boyutu", 8));
        this.dateFormat = config.getString("genel.tarih-formati", "dd.MM.yyyy HH:mm");
        for (String cmd : config.getStringList("genel.engellenen-komutlar")) blockedCommands.add(cmd.toLowerCase(Locale.ROOT));

        Text.unitNames = new String[]{
                config.getString("zaman-birimleri.gun", "gün"), config.getString("zaman-birimleri.saat", "saat"),
                config.getString("zaman-birimleri.dakika", "dakika"), config.getString("zaman-birimleri.saniye", "saniye"),
                config.getString("zaman-birimleri.sinirsiz", "Sınırsız")};

        ConfigurationSection limits = config.getConfigurationSection("msustur-limitleri");
        if (limits != null) {
            for (String rank : limits.getKeys(false)) {
                Long limit = Text.parseDuration(limits.getString(rank));
                if (limit == null) errors.add("msustur-limitleri." + rank + ": geçersiz süre");
                else manualLimits.put(rank.toLowerCase(Locale.ROOT), limit);
            }
        }

        loadCategories(reasonsFile.getConfigurationSection("kategoriler"), errors);

        // ---- Uyarı sistemi ----
        String w = "uyari-sistemi.";
        long warnForgetRaw = durationOr(config.getString(w + "unutma-suresi", "7g"), 7L * 86_400_000, w + "unutma-suresi", errors);
        this.warnForget = warnForgetRaw == Text.PERMANENT ? 0 : warnForgetRaw;
        this.warnScreen = readScreen(config, w + "ekran", "&c&l⚠ UYARI ⚠", "&f{sebep}", "minecraft:entity.villager.no");
        this.muteScreen = readScreen(config, w + "mute-ekrani", "&4&lSUSTURULDUN", "&f{sebep} &7- &c{sure}", "minecraft:block.anvil.land");
        this.newPlayerProtection = config.getBoolean(w + "yeni-oyuncu-korumasi.acik", true);
        Long playtime = Text.parseDuration(config.getString(w + "yeni-oyuncu-korumasi.oynama-suresi", "3sa"));
        if (playtime == null || playtime == Text.PERMANENT) errors.add(w + "yeni-oyuncu-korumasi.oynama-suresi: geçersiz süre");
        this.newPlayerPlaytime = (playtime == null || playtime == Text.PERMANENT) ? 3 * 3_600_000L : playtime;
        for (String key : config.getStringList(w + "yeni-oyuncu-korumasi.haric-sebepler")) newPlayerExcluded.add(Text.key(key));
        loadWarnReasons(warnsFile == null ? null : warnsFile.getConfigurationSection("sebepler"), errors);

        errors.forEach(e -> log.warning("[Ayar hatası] " + e));
        this.hadErrors = !errors.isEmpty();
    }

    static Settings load(ConfigurationSection config, ConfigurationSection reasonsFile, ConfigurationSection warnsFile, Logger log) {
        return new Settings(config, reasonsFile, warnsFile, log);
    }

    private static Screen readScreen(ConfigurationSection c, String path, String title, String subtitle, String sound) {
        return new Screen(c.getString(path + ".baslik", title), c.getString(path + ".alt-baslik", subtitle),
                c.getString(path + ".alt-baslik-mesajsiz", "&e{sebep}"),
                (int) (c.getDouble(path + ".giris", 0.5) * 20), (int) (c.getDouble(path + ".kalma", 5) * 20), (int) (c.getDouble(path + ".cikis", 1) * 20),
                c.getString(path + ".ses", sound), (float) c.getDouble(path + ".ses-seviyesi", 1.0), (float) c.getDouble(path + ".ses-perdesi", 1.0));
    }

    private void loadWarnReasons(ConfigurationSection root, List<String> errors) {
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
                Reason linked = findReason(mute);
                if (linked == null) errors.add(path + ".mute-sebebi: '" + mute + "' diye bir mute sebebi yok, otomatik mute kapatıldı");
                else muteKey = linked.key();
            }
            int threshold = (int) r.getLong("mute-icin-uyari", 2);
            if (threshold < 0) {
                errors.add(path + ".mute-icin-uyari: negatif olamaz, 2 kullanıldı");
                threshold = 2;
            }
            String permission = r.getString("yetki", "");
            WarnReason reason = new WarnReason(key, r.getString("isim", key), muteKey, threshold, r.getString("mesaj", ""),
                    permission == null || permission.isBlank() ? null : permission.trim(), List.copyOf(r.getStringList("takma-adlar")));

            if (warnLookup.containsKey(Text.compact(key))) {
                errors.add(path + ": '" + key + "' adı başka bir uyarı sebebiyle çakışıyor, atlandı");
                continue;
            }
            for (String name : concat(key, reason.name(), reason.aliases())) {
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

    private void loadCategories(ConfigurationSection root, List<String> errors) {
        if (root == null) {
            errors.add("sebepler.yml içinde 'kategoriler' bölümü yok");
            return;
        }
        for (String catKey : root.getKeys(false)) {
            ConfigurationSection c = root.getConfigurationSection(catKey);
            if (c == null) continue;
            String path = "kategoriler." + catKey;

            long forget = this.forgetAfter;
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
                    Reason reason = r == null ? null : readReason(catKey, reasonKey, r, path + ".sebepler." + reasonKey, errors);
                    if (reason != null) reasons.put(reasonKey, reason);
                }
            }
            categories.put(catKey, new Category(catKey, c.getString("isim", catKey), forget, weight, Collections.unmodifiableMap(reasons)));
        }
    }

    private Reason readReason(String catKey, String key, ConfigurationSection r, String path, List<String> errors) {
        Long duration = Text.parseDuration(r.getString("sure"));
        if (duration == null) {
            errors.add(path + ".sure: geçersiz veya eksik süre, sebep atlandı");
            return null;
        }
        Rule repeat = Rule.parse(r.getString("tekrar", "yok"));
        if (repeat == null) {
            errors.add(path + ".tekrar: geçersiz değer (örn: x2, +1sa, yok), artış kapatıldı");
            repeat = Rule.NONE;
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
        register(key, reason, path, errors);
        register(reason.name(), reason, path, errors);
        for (String alias : reason.aliases()) register(alias, reason, path, errors);
        return reason;
    }

    private void register(String name, Reason reason, String path, List<String> errors) {
        Reason existing = reasonLookup.putIfAbsent(Text.compact(name), reason);
        if (existing != null && existing != reason) errors.add(path + ": '" + name + "' adı '" + existing.key() + "' sebebinde de kullanılıyor");
    }

    /** "30sn" → ms; "yok" veya "0" → 0 (kapalı). */
    private static long readCooldown(String raw, List<String> errors) {
        String v = raw == null ? "" : Text.fold(raw);
        if (v.equals("yok") || v.equals("0")) return 0;
        long value = durationOr(raw, 30_000, "genel.islem-bekleme-suresi", errors);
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

    // ---- Sorgular ----

    /** Komutta yazılan sebebi bulur (anahtar, isim veya takma ad). */
    Reason findReason(String input) {
        return reasonLookup.get(Text.compact(input));
    }

    boolean isNameTaken(String name) {
        return reasonLookup.containsKey(Text.compact(name));
    }

    Category category(String key) {
        return categories.get(key);
    }

    /** Bir kaydın şu anki kategorisi (sebep sonradan taşındıysa yeni yerini esas alır). */
    String categoryOf(Punishment p) {
        Reason r = findReasonByKey(p.reasonKey());
        return r != null ? r.categoryKey() : p.categoryKey();
    }

    Reason findReasonByKey(String key) {
        for (Category c : categories.values()) {
            Reason r = c.reasons().get(key);
            if (r != null) return r;
        }
        return null;
    }

    /** /uyar'da yazılan sebebi bulur (anahtar, isim veya takma ad). */
    WarnReason findWarnReason(String input) {
        return warnLookup.get(Text.compact(input));
    }

    /** Bu mute sebebine bağlı ilk /uyar sebebi (açıklama mesajını ödünç almak için), yoksa null. */
    WarnReason warnLinkedTo(String muteReasonKey) {
        return warnReasons.values().stream().filter(w -> muteReasonKey.equals(w.muteReasonKey())).findFirst().orElse(null);
    }

    boolean isWarnNameTaken(String name) {
        return warnLookup.containsKey(Text.compact(name));
    }

    int reasonCount() {
        return categories.values().stream().mapToInt(c -> c.reasons().size()).sum();
    }

    /** Yetkilinin /msustur ile verebileceği en uzun süre (rütbe izinlerine göre). */
    long manualLimit(CommandSender sender) {
        if (!(sender instanceof Player)) return Text.PERMANENT;
        Long best = null;
        for (Map.Entry<String, Long> e : manualLimits.entrySet()) {
            if (e.getKey().equals("varsayilan") || !sender.hasPermission("diyojenmute.msustur.limit." + e.getKey())) continue;
            best = (best == null) ? e.getValue() : longer(best, e.getValue());
        }
        if (best == null) best = manualLimits.getOrDefault("varsayilan", Text.PERMANENT);
        return best;
    }

    private static long longer(long a, long b) {
        if (a == Text.PERMANENT || b == Text.PERMANENT) return Text.PERMANENT;
        return Math.max(a, b);
    }

    // ---- Mesajlar ----

    /** Mesajı alır, {anahtar} yer tutucularını doldurur ve renklendirir. Örn: msg("muaf", "oyuncu", "Ali") */
    String msg(String key, Object... placeholders) {
        // Varsayılansız okunur: anahtar config.yml'de yoksa (eski sürümden kalma dosya) jar içindeki varsayılan kullanılır
        String text = config.getString("mesajlar." + key);
        if (text == null) text = "&c[eksik mesaj: " + key + "]";
        text = text.replace("{onek}", config.getString("mesajlar.onek", "")).replace("\\n", "\n");
        return Text.color(fill(text, placeholders));
    }

    /** {anahtar} yer tutucularını sırayla verilen değerlerle doldurur: fill("{a}-{b}", "a", 1, "b", 2) → "1-2" */
    static String fill(String text, Object... placeholders) {
        if (text == null) return "";
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            text = text.replace("{" + placeholders[i] + "}", String.valueOf(placeholders[i + 1]));
        }
        return text;
    }

    /** Mesajı (çok satırlıysa satır satır) gönderir. Boş mesaj gönderilmez. */
    static void send(CommandSender to, String coloredText) {
        if (to == null || coloredText == null || coloredText.isBlank()) return;
        for (String line : coloredText.split("\n")) to.sendMessage(line);
    }
}
