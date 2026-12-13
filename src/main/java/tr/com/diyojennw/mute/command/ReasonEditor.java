package tr.com.diyojennw.mute.command;

import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.RepeatRule;
import tr.com.diyojennw.mute.util.Text;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.List;

import static tr.com.diyojennw.mute.command.AdminEdits.INVALID;
import static tr.com.diyojennw.mute.command.AdminEdits.Result;
import static tr.com.diyojennw.mute.command.AdminEdits.aliasList;
import static tr.com.diyojennw.mute.command.AdminEdits.invalidField;
import static tr.com.diyojennw.mute.command.AdminEdits.isNone;
import static tr.com.diyojennw.mute.command.AdminEdits.lastSegment;
import static tr.com.diyojennw.mute.command.AdminEdits.store;
import static tr.com.diyojennw.mute.command.AdminEdits.validDuration;
import static tr.com.diyojennw.mute.command.BaseCommand.join;
import static tr.com.diyojennw.mute.command.CategoryEditor.categoryPath;

final class ReasonEditor {
    static final List<String> REASON_FIELDS = List.of("isim", "sure", "tekrar", "maksimum", "once-uyari", "yetki", "takma-adlar", "kategori");

    private ReasonEditor() {}

    static Result add(YamlConfiguration y, String[] args, Settings s) {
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

    static Result setField(YamlConfiguration y, String[] args, Settings s) {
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

    static Result remove(YamlConfiguration y, String[] args, Settings s) {
        String path = reasonPath(y, args[2], s);
        if (path == null) return Result.fail(s.msg("sebep-bulunamadi", "girdi", args[2]));
        y.set(path, null);
        return Result.ok(s.msg("sebep-silindi", "anahtar", lastSegment(path)));
    }

    private static Result moveReason(YamlConfiguration y, String fromPath, String key, String newCategory, Settings s) {
        if (!y.isConfigurationSection(categoryPath(newCategory))) return Result.fail(s.msg("kategori-yok", "anahtar", newCategory));
        ConfigurationSection old = y.getConfigurationSection(fromPath);
        String toPath = categoryPath(newCategory) + ".sebepler." + key;
        for (String field : old.getKeys(false)) y.set(toPath + "." + field, old.get(field));
        y.set(fromPath, null);
        return Result.ok(s.msg("ayar-guncellendi", "hedef", key, "alan", "kategori", "deger", newCategory));
    }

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

    private static String keyOf(Reason r) { return r == null ? null : r.key(); }

    private static Object parseBoolean(String value) {
        return switch (Text.fold(value)) {
            case "evet", "true", "acik", "1" -> true;
            case "hayir", "false", "kapali", "0" -> false;
            default -> INVALID;
        };
    }
}
