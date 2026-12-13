package tr.com.diyojennw.mute.command;

import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.util.Text;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.List;

import static tr.com.diyojennw.mute.command.AdminEdits.INVALID;
import static tr.com.diyojennw.mute.command.AdminEdits.Result;
import static tr.com.diyojennw.mute.command.AdminEdits.invalidField;
import static tr.com.diyojennw.mute.command.AdminEdits.isNone;
import static tr.com.diyojennw.mute.command.AdminEdits.store;
import static tr.com.diyojennw.mute.command.AdminEdits.validDuration;
import static tr.com.diyojennw.mute.command.BaseCommand.join;

final class CategoryEditor {
    static final List<String> CATEGORY_FIELDS = List.of("isim", "unutma-suresi", "farkli-sebep-etkisi");
    private static final double MAX_OTHER_REASON_WEIGHT = 10;

    private CategoryEditor() {}

    static Result add(YamlConfiguration y, String[] args, Settings s) {
        String key = Text.key(args[2]);
        if (key.isEmpty()) return Result.fail(s.msg("gecersiz-anahtar"));
        if (y.contains(categoryPath(key))) return Result.fail(s.msg("kategori-var", "anahtar", key));
        y.set(categoryPath(key) + ".isim", join(args, 3));
        y.set(categoryPath(key) + ".farkli-sebep-etkisi", 1);
        y.createSection(categoryPath(key) + ".sebepler");
        return Result.ok(s.msg("kategori-eklendi", "anahtar", key));
    }

    static Result setField(YamlConfiguration y, String[] args, Settings s) {
        String key = Text.key(args[2]);
        String field = Text.fold(args[3]);
        String value = join(args, 4);
        if (!y.isConfigurationSection(categoryPath(key))) return Result.fail(s.msg("kategori-yok", "anahtar", key));
        if (!CATEGORY_FIELDS.contains(field)) return invalidField(field, CATEGORY_FIELDS, s);

        Object stored = switch (field) {
            case "isim" -> value;
            case "unutma-suresi" -> isNone(value) ? null : validDuration(value);
            default -> parseNumber(value, 0, MAX_OTHER_REASON_WEIGHT); // farkli-sebep-etkisi
        };
        return store(y, categoryPath(key), key, field, value, stored, s);
    }

    static Result remove(YamlConfiguration y, String[] args, Settings s) {
        String key = Text.key(args[2]);
        if (!y.isConfigurationSection(categoryPath(key))) return Result.fail(s.msg("kategori-yok", "anahtar", key));
        ConfigurationSection reasons = y.getConfigurationSection(categoryPath(key) + ".sebepler");
        if (reasons != null && !reasons.getKeys(false).isEmpty()) return Result.fail(s.msg("kategori-dolu"));
        y.set(categoryPath(key), null);
        return Result.ok(s.msg("kategori-silindi", "anahtar", key));
    }

    private static Object parseNumber(String value, double min, double max) {
        try {
            double n = Double.parseDouble(value.replace(',', '.'));
            return n >= min && n <= max ? n : INVALID;
        } catch (NumberFormatException e) {
            return INVALID;
        }
    }

    static String categoryPath(String key) {
        return "kategoriler." + key;
    }
}
