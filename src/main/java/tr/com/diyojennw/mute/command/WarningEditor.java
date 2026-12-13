package tr.com.diyojennw.mute.command;

import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.util.Text;

import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.List;

import static tr.com.diyojennw.mute.command.AdminEdits.INVALID;
import static tr.com.diyojennw.mute.command.AdminEdits.Result;
import static tr.com.diyojennw.mute.command.AdminEdits.aliasList;
import static tr.com.diyojennw.mute.command.AdminEdits.invalidField;
import static tr.com.diyojennw.mute.command.AdminEdits.isNone;
import static tr.com.diyojennw.mute.command.AdminEdits.lastSegment;
import static tr.com.diyojennw.mute.command.AdminEdits.store;
import static tr.com.diyojennw.mute.command.BaseCommand.join;

final class WarningEditor {
    static final List<String> WARN_FIELDS = List.of("isim", "mute-sebebi", "mute-icin-uyari", "mesaj", "takma-adlar", "yetki");
    private static final int DEFAULT_THRESHOLD = 2;
    private static final int MAX_THRESHOLD = 20;

    private WarningEditor() {}

    static Result add(YamlConfiguration y, String[] args, Settings s) {
        String key = Text.key(args[2]);
        if (key.isEmpty()) return Result.fail(s.msg("gecersiz-anahtar"));
        if (s.isWarnNameTaken(key) || y.contains(warnPath(key))) return Result.fail(s.msg("uyari-var", "anahtar", key));
        Object mute = muteReasonKey(args[3], s);
        if (mute == INVALID) return Result.fail(s.msg("mute-sebebi-yok", "girdi", args[3]));

        String path = warnPath(key);
        y.set(path + ".isim", join(args, 4));
        y.set(path + ".mute-sebebi", mute);
        y.set(path + ".mute-icin-uyari", DEFAULT_THRESHOLD);
        y.set(path + ".mesaj", "");
        Component state = mute.equals("yok") ? s.msg("uyari-durum-mutesiz")
                : s.msg("uyari-durum-mute", "esik", DEFAULT_THRESHOLD, "mute", s.configText(s.findReasonByKey((String) mute).name()));
        return Result.ok(s.msg("uyari-eklendi", "anahtar", key, "durum", state));
    }

    static Result setField(YamlConfiguration y, String[] args, Settings s) {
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

    static Result remove(YamlConfiguration y, String[] args, Settings s) {
        String path = existingWarnPath(y, args[2], s);
        if (path == null) return Result.fail(s.msg("uyari-sebep-bulunamadi", "girdi", args[2]));
        y.set(path, null);
        return Result.ok(s.msg("uyari-silindi", "anahtar", lastSegment(path)));
    }

    private static String warnPath(String key) {
        return "sebepler." + key;
    }

    private static String existingWarnPath(YamlConfiguration y, String input, Settings s) {
        WarnReason w = s.findWarnReason(input);
        String path = warnPath(w != null ? w.key() : Text.key(input));
        return y.isConfigurationSection(path) ? path : null;
    }

    private static Object muteReasonKey(String value, Settings s) {
        if (isNone(value)) return "yok";
        Reason r = s.findReason(value);
        return r == null ? INVALID : r.key();
    }

    private static Object parseCount(String value) {
        try {
            int n = Integer.parseInt(value.trim());
            return n >= 0 && n <= MAX_THRESHOLD ? n : INVALID;
        } catch (NumberFormatException e) {
            return INVALID;
        }
    }

    private static String keyOf(WarnReason reason) { return reason == null ? null : reason.key(); }
}
