package tr.com.diyojennw.mute.command;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.RepeatRule;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;
import java.util.function.Function;

/**
 * /cezasistemi — oyun içinden kategori, mute sebebi ve uyarı sebebi yönetimi (yalnızca diyojenmute.admin).
 * Her değişiklik sebepler.yml / uyarilar.yml dosyasına yazılır ve ayarlar anında yenilenir.
 */
public final class AdminCommand extends BaseCommand {

    private static final List<String> CATEGORY_FIELDS = List.of("isim", "unutma-suresi", "farkli-sebep-etkisi");
    private static final List<String> REASON_FIELDS = List.of("isim", "sure", "tekrar", "maksimum", "once-uyari", "yetki", "takma-adlar", "kategori");
    private static final List<String> WARN_FIELDS = List.of("isim", "mute-sebebi", "mute-icin-uyari", "mesaj", "takma-adlar", "yetki");

    /** Değer doğrulamasında "geçersiz" işareti (null = alanı sil anlamına geldiği için ayrı bir nesne). */
    private static final Object INVALID = new Object();

    public AdminCommand(DiyojenMute plugin) {
        super(plugin);
    }

    @Override
    protected String permission(String command) {
        return "diyojenmute.admin";
    }

    @Override
    protected void execute(CommandSender sender, String command, String[] args, Settings s) {
        String sub = args.length > 0 ? Text.fold(args[0]) : "";
        String action = args.length > 1 ? Text.fold(args[1]) : "";
        File reasons = plugin.reasonsFile();
        File warns = plugin.warnsFile();

        switch (sub + " " + action) {
            case "kategori ekle"   -> edit(sender, args, 4, reasons, y -> addCategory(y, args, s));
            case "kategori ayarla" -> edit(sender, args, 5, reasons, y -> setCategoryField(y, args, s));
            case "kategori sil"    -> edit(sender, args, 3, reasons, y -> removeCategory(y, args, s));
            case "sebep ekle"      -> edit(sender, args, 6, reasons, y -> addReason(y, args, s));
            case "sebep ayarla"    -> edit(sender, args, 5, reasons, y -> setReasonField(y, args, s));
            case "sebep sil"       -> edit(sender, args, 3, reasons, y -> removeReason(y, args, s));
            case "uyari ekle"      -> edit(sender, args, 5, warns, y -> addWarn(y, args, s));
            case "uyari ayarla"    -> edit(sender, args, 5, warns, y -> setWarnField(y, args, s));
            case "uyari sil"       -> edit(sender, args, 3, warns, y -> removeWarn(y, args, s));
            default -> {
                if (sub.equals("yenile")) reload(sender);
                else if (sub.equals("kayitsil")) deleteRecord(sender, args, s);
                else Settings.send(sender, s.msg("admin-yardim"));
            }
        }
    }

    // ===================== Dosya düzenleme altyapısı =====================

    /** Bir düzenlemenin sonucu: changed ise dosya kaydedilip ayarlar yenilenir. */
    private record Result(boolean changed, Component message) {
        static Result fail(Component message) { return new Result(false, message); }
        static Result ok(Component message) { return new Result(true, message); }
    }

    private interface Edit { Result apply(YamlConfiguration file) throws Exception; }

    /** Dosyayı açar, düzenlemeyi uygular, kaydedip ayarları yeniler. Veritabanı iş parçacığında sırayla çalışır. */
    private void edit(CommandSender sender, String[] args, int minArgs, File file, Edit edit) {
        Settings s = plugin.settings();
        if (args.length < minArgs) {
            Settings.send(sender, s.msg("admin-yardim"));
            return;
        }
        plugin.service().run(() -> {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            Result result = edit.apply(yaml);
            if (result.changed()) {
                yaml.save(file);
                plugin.reloadSettings();
            }
            Settings.send(sender, result.message());
            return null;
        }).exceptionally(e -> {
            Settings.send(sender, s.msg("yenileme-hatasi"));
            return null;
        });
    }

    // /cezasistemi yenile
    private void reload(CommandSender sender) {
        plugin.service().run(() -> {
            boolean ok = plugin.reloadSettings();
            Settings s = plugin.settings();
            Settings.send(sender, ok
                    ? s.msg("yenilendi", "kategori", s.categories.size(), "sebep", s.reasonCount(), "uyari", s.warnReasons.size())
                    : s.msg("yenileme-hatasi"));
            return null;
        });
    }

    // /cezasistemi kayitsil <id>
    private void deleteRecord(CommandSender sender, String[] args, Settings s) {
        long id;
        try {
            id = Long.parseLong(args.length > 1 ? args[1].replace("#", "") : "");
        } catch (NumberFormatException e) {
            Settings.send(sender, s.msg("admin-yardim"));
            return;
        }
        plugin.service().run(() -> plugin.service().deleteRecord(id))
                .thenAccept(r -> Settings.send(sender, r.isPresent()
                        ? s.msg("kayit-silindi", "id", id, "oyuncu", r.get().playerName())
                        : s.msg("kayit-yok", "id", id)))
                .exceptionally(e -> { Settings.send(sender, s.msg("veritabani-hatasi")); return null; });
    }

    // ===================== Kategori (sebepler.yml) =====================

    // kategori ekle <anahtar> <isim...>
    private Result addCategory(YamlConfiguration y, String[] args, Settings s) {
        String key = Text.key(args[2]);
        if (key.isEmpty()) return Result.fail(s.msg("gecersiz-anahtar"));
        if (y.contains(categoryPath(key))) return Result.fail(s.msg("kategori-var", "anahtar", key));
        y.set(categoryPath(key) + ".isim", join(args, 3));
        y.set(categoryPath(key) + ".farkli-sebep-etkisi", 1);
        y.createSection(categoryPath(key) + ".sebepler");
        return Result.ok(s.msg("kategori-eklendi", "anahtar", key));
    }

    // kategori ayarla <anahtar> <alan> <değer...>
    private Result setCategoryField(YamlConfiguration y, String[] args, Settings s) {
        String key = Text.key(args[2]);
        String field = Text.fold(args[3]);
        String value = join(args, 4);
        if (!y.isConfigurationSection(categoryPath(key))) return Result.fail(s.msg("kategori-yok", "anahtar", key));
        if (!CATEGORY_FIELDS.contains(field)) return invalidField(field, CATEGORY_FIELDS, s);

        Object stored = switch (field) {
            case "isim" -> value;
            case "unutma-suresi" -> isNone(value) ? null : validDuration(value);
            default -> parseNumber(value, 0, 10); // farkli-sebep-etkisi
        };
        return store(y, categoryPath(key), key, field, value, stored, s);
    }

    // kategori sil <anahtar>   (yalnızca boşsa)
    private Result removeCategory(YamlConfiguration y, String[] args, Settings s) {
        String key = Text.key(args[2]);
        if (!y.isConfigurationSection(categoryPath(key))) return Result.fail(s.msg("kategori-yok", "anahtar", key));
        ConfigurationSection reasons = y.getConfigurationSection(categoryPath(key) + ".sebepler");
        if (reasons != null && !reasons.getKeys(false).isEmpty()) return Result.fail(s.msg("kategori-dolu"));
        y.set(categoryPath(key), null);
        return Result.ok(s.msg("kategori-silindi", "anahtar", key));
    }

    // ===================== Mute sebebi (sebepler.yml) =====================

    // sebep ekle <kategori> <anahtar> <süre> <isim...>
    private Result addReason(YamlConfiguration y, String[] args, Settings s) {
        String category = Text.key(args[2]);
        String key = Text.key(args[3]);
        if (!y.isConfigurationSection(categoryPath(category))) return Result.fail(s.msg("kategori-yok", "anahtar", category));
        if (key.isEmpty()) return Result.fail(s.msg("gecersiz-anahtar"));
        if (s.isNameTaken(key)) return Result.fail(s.msg("sebep-var", "anahtar", key));
        Long duration = Text.parseDuration(args[4]);
        if (duration == null) return Result.fail(s.msg("gecersiz-sure", "girdi", args[4]));

        String path = categoryPath(category) + ".sebepler." + key;
        y.set(path + ".isim", join(args, 5));
        y.set(path + ".sure", args[4]);
        y.set(path + ".tekrar", "yok");
        return Result.ok(s.msg("sebep-eklendi", "anahtar", key, "kategori", category, "sure", Text.formatDuration(duration)));
    }

    // sebep ayarla <anahtar> <alan> <değer...>
    private Result setReasonField(YamlConfiguration y, String[] args, Settings s) {
        String path = reasonPath(y, args[2], s);
        String field = Text.fold(args[3]);
        String value = join(args, 4);
        if (path == null) return Result.fail(s.msg("sebep-bulunamadi", "girdi", args[2]));
        if (!REASON_FIELDS.contains(field)) return invalidField(field, REASON_FIELDS, s);
        String key = lastSegment(path);
        if (field.equals("kategori")) return moveReason(y, path, key, Text.key(value), s);

        Object stored = switch (field) {
            case "isim" -> value;
            case "sure" -> validDuration(value);
            case "tekrar" -> RepeatRule.parse(value) != null ? value : INVALID;
            case "maksimum" -> isNone(value) ? null : validDuration(value);
            case "once-uyari" -> parseBoolean(value);
            case "yetki" -> isNone(value) ? null : value.trim();
            default -> isNone(value) ? null : aliasList(value, key, alias -> keyOf(s.findReason(alias))); // takma-adlar
        };
        return store(y, path, key, field, value, stored, s);
    }

    private Result moveReason(YamlConfiguration y, String fromPath, String key, String newCategory, Settings s) {
        if (!y.isConfigurationSection(categoryPath(newCategory))) return Result.fail(s.msg("kategori-yok", "anahtar", newCategory));
        ConfigurationSection old = y.getConfigurationSection(fromPath);
        String toPath = categoryPath(newCategory) + ".sebepler." + key;
        for (String field : old.getKeys(false)) y.set(toPath + "." + field, old.get(field));
        y.set(fromPath, null);
        return Result.ok(s.msg("ayar-guncellendi", "hedef", key, "alan", "kategori", "deger", newCategory));
    }

    // sebep sil <anahtar>
    private Result removeReason(YamlConfiguration y, String[] args, Settings s) {
        String path = reasonPath(y, args[2], s);
        if (path == null) return Result.fail(s.msg("sebep-bulunamadi", "girdi", args[2]));
        y.set(path, null);
        return Result.ok(s.msg("sebep-silindi", "anahtar", lastSegment(path)));
    }

    // ===================== Uyarı sebebi (uyarilar.yml) =====================

    // uyari ekle <anahtar> <mute-sebebi|yok> <isim...>
    private Result addWarn(YamlConfiguration y, String[] args, Settings s) {
        String key = Text.key(args[2]);
        if (key.isEmpty()) return Result.fail(s.msg("gecersiz-anahtar"));
        if (s.isWarnNameTaken(key) || y.contains(warnPath(key))) return Result.fail(s.msg("uyari-var", "anahtar", key));
        Object mute = muteReasonKey(args[3], s);
        if (mute == INVALID) return Result.fail(s.msg("mute-sebebi-yok", "girdi", args[3]));

        String path = warnPath(key);
        y.set(path + ".isim", join(args, 4));
        y.set(path + ".mute-sebebi", mute);
        y.set(path + ".mute-icin-uyari", 2);
        y.set(path + ".mesaj", "");
        Component state = mute.equals("yok") ? s.msg("uyari-durum-mutesiz")
                : s.msg("uyari-durum-mute", "esik", 2, "mute", s.configText(s.findReasonByKey((String) mute).name()));
        return Result.ok(s.msg("uyari-eklendi", "anahtar", key, "durum", state));
    }

    // uyari ayarla <anahtar> <alan> <değer...>
    private Result setWarnField(YamlConfiguration y, String[] args, Settings s) {
        String path = existingWarnPath(y, args[2], s);
        String field = Text.fold(args[3]);
        String value = join(args, 4);
        if (path == null) return Result.fail(s.msg("uyari-sebep-bulunamadi", "girdi", args[2]));
        if (!WARN_FIELDS.contains(field)) return invalidField(field, WARN_FIELDS, s);
        String key = lastSegment(path);

        Object stored = switch (field) {
            case "isim" -> value;
            case "mute-sebebi" -> muteReasonKey(value, s);
            case "mute-icin-uyari" -> parseCount(value);
            case "mesaj" -> isNone(value) ? "" : value;
            case "yetki" -> isNone(value) ? null : value.trim();
            default -> isNone(value) ? null : aliasList(value, key, alias -> keyOf(s.findWarnReason(alias))); // takma-adlar
        };
        return store(y, path, key, field, value, stored, s);
    }

    // uyari sil <anahtar>
    private Result removeWarn(YamlConfiguration y, String[] args, Settings s) {
        String path = existingWarnPath(y, args[2], s);
        if (path == null) return Result.fail(s.msg("uyari-sebep-bulunamadi", "girdi", args[2]));
        y.set(path, null);
        return Result.ok(s.msg("uyari-silindi", "anahtar", lastSegment(path)));
    }

    // ===================== Ortak yardımcılar =====================

    /** Doğrulanmış değeri yazar (null → alanı siler) ya da "geçersiz değer" der. */
    private static Result store(YamlConfiguration y, String path, String key, String field, String raw, Object stored, Settings s) {
        if (stored == INVALID) return Result.fail(s.msg("gecersiz-deger", "deger", raw));
        y.set(path + "." + field, stored);
        Object display = stored == null ? "yok" : stored;
        if ("isim".equals(field) || "mesaj".equals(field)) display = s.configText((String) display);
        return Result.ok(s.msg("ayar-guncellendi", "hedef", key, "alan", field, "deger", display));
    }

    private static Result invalidField(String field, List<String> valid, Settings s) {
        return Result.fail(s.msg("gecersiz-alan", "alan", field, "gecerli", String.join(", ", valid)));
    }

    private static String categoryPath(String key) {
        return "kategoriler." + key;
    }

    private static String warnPath(String key) {
        return "sebepler." + key;
    }

    private static String lastSegment(String path) {
        return path.substring(path.lastIndexOf('.') + 1);
    }

    /** Mute sebebinin dosyadaki yolu (anahtar, isim veya takma adla aranır), yoksa null. */
    private static String reasonPath(YamlConfiguration y, String input, Settings s) {
        Reason r = s.findReason(input);
        String key = r != null ? r.key() : Text.key(input);
        ConfigurationSection categories = y.getConfigurationSection("kategoriler");
        if (categories == null) return null;
        for (String category : categories.getKeys(false)) {
            String path = categoryPath(category) + ".sebepler." + key;
            if (y.isConfigurationSection(path)) return path;
        }
        return null;
    }

    /** Uyarı sebebinin dosyadaki yolu (anahtar, isim veya takma adla aranır), yoksa null. */
    private static String existingWarnPath(YamlConfiguration y, String input, Settings s) {
        WarnReason w = s.findWarnReason(input);
        String path = warnPath(w != null ? w.key() : Text.key(input));
        return y.isConfigurationSection(path) ? path : null;
    }

    private static String keyOf(Reason r) { return r == null ? null : r.key(); }

    private static String keyOf(WarnReason w) { return w == null ? null : w.key(); }

    /** "yok" ya da var olan bir mute sebebinin anahtarı. */
    private static Object muteReasonKey(String value, Settings s) {
        if (isNone(value)) return "yok";
        Reason r = s.findReason(value);
        return r == null ? INVALID : r.key();
    }

    /**
     * "a, b, c" → takma ad listesi. Başka bir sebebe ait bir ad varsa geçersizdir.
     *
     * @param ownerOf adın hangi sebebe ait olduğunu döner (yoksa null)
     */
    private static Object aliasList(String value, String ownKey, Function<String, String> ownerOf) {
        List<String> list = new ArrayList<>();
        for (String part : value.split(",")) {
            String alias = Text.key(part);
            if (alias.isEmpty()) continue;
            String owner = ownerOf.apply(alias);
            if (owner != null && !owner.equals(ownKey)) return INVALID;
            list.add(alias);
        }
        return list;
    }

    private static boolean isNone(String value) {
        String v = Text.fold(value);
        return v.isEmpty() || v.equals("yok") || v.equals("-");
    }

    private static Object validDuration(String value) {
        return Text.parseDuration(value) != null ? value : INVALID;
    }

    private static Object parseBoolean(String value) {
        return switch (Text.fold(value)) {
            case "evet", "true", "acik", "1" -> true;
            case "hayir", "false", "kapali", "0" -> false;
            default -> INVALID;
        };
    }

    private static Object parseNumber(String value, double min, double max) {
        try {
            double n = Double.parseDouble(value.replace(',', '.'));
            return n >= min && n <= max ? n : INVALID;
        } catch (NumberFormatException e) {
            return INVALID;
        }
    }

    private static Object parseCount(String value) {
        try {
            int n = Integer.parseInt(value.trim());
            return n >= 0 && n <= 20 ? n : INVALID;
        } catch (NumberFormatException e) {
            return INVALID;
        }
    }

    // ===================== Tab tamamlama =====================

    @Override
    protected List<String> suggestions(CommandSender sender, String command, String[] args, Settings s) {
        if (args.length == 1) return List.of("yenile", "kategori", "sebep", "uyari", "kayitsil");
        String sub = Text.fold(args[0]);
        if (!List.of("kategori", "sebep", "uyari").contains(sub)) return List.of();
        if (args.length == 2) return List.of("ekle", "ayarla", "sil");

        String action = Text.fold(args[1]);
        String field = args.length > 3 ? Text.fold(args[3]) : "";
        List<String> categories = List.copyOf(s.categories.keySet());
        List<String> reasons = s.categories.values().stream().flatMap(c -> c.reasons().keySet().stream()).toList();
        List<String> reasonsOrNone = new ArrayList<>(reasons);
        reasonsOrNone.add("yok");

        return switch (sub + " " + action + " " + args.length) {
            case "kategori ayarla 3", "kategori sil 3" -> categories;
            case "kategori ayarla 4" -> CATEGORY_FIELDS;
            case "sebep ekle 3" -> categories;
            case "sebep ayarla 3", "sebep sil 3" -> reasons;
            case "sebep ayarla 4" -> REASON_FIELDS;
            case "sebep ekle 5" -> List.of("10dk", "1sa", "2sa", "12sa", "1g", "sinirsiz");
            case "sebep ayarla 5" -> switch (field) {
                case "tekrar" -> List.of("x2", "x3", "+30dk", "+1sa", "yok");
                case "once-uyari" -> List.of("evet", "hayir");
                case "kategori" -> categories;
                case "sure", "maksimum" -> List.of("1sa", "12sa", "1g", "7g", "30g", "yok");
                default -> List.of();
            };
            case "uyari ayarla 3", "uyari sil 3" -> List.copyOf(s.warnReasons.keySet());
            case "uyari ekle 4" -> reasonsOrNone;
            case "uyari ayarla 4" -> WARN_FIELDS;
            case "uyari ayarla 5" -> switch (field) {
                case "mute-sebebi" -> reasonsOrNone;
                case "mute-icin-uyari" -> List.of("1", "2", "3", "0");
                default -> List.of();
            };
            default -> List.of();
        };
    }
}
