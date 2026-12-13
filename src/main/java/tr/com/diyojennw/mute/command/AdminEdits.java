package tr.com.diyojennw.mute.command;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.util.Text;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

final class AdminEdits {
    // Alanı silmek için null kullanıldığı için geçersiz değer ayrı işaretlenir.
    static final Object INVALID = new Object();

    private final DiyojenMute plugin;

    AdminEdits(DiyojenMute plugin) {
        this.plugin = plugin;
    }

    /** Bir düzenlemenin sonucu: changed ise dosya kaydedilip ayarlar yenilenir. */
    record Result(boolean changed, Component message) {
        static Result fail(Component message) { return new Result(false, message); }
        static Result ok(Component message) { return new Result(true, message); }
    }

    interface Edit { Result apply(YamlConfiguration file) throws Exception; }

    /** Dosyayı açar, düzenlemeyi uygular, kaydedip ayarları yeniler. Veritabanı iş parçacığında sırayla çalışır. */
    void edit(CommandSender sender, String[] args, int minArgs, File file, Edit edit) {
        Settings s = plugin.settings();
        if (args.length < minArgs) {
            Messages.send(sender, s.msg("admin-yardim"));
            return;
        }
        plugin.service().run(() -> {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            Result result = edit.apply(yaml);
            if (result.changed()) {
                yaml.save(file);
                plugin.reloadSettings();
            }
            Messages.send(sender, result.message());
            return null;
        }).exceptionally(e -> {
            Messages.send(sender, s.msg("yenileme-hatasi"));
            return null;
        });
    }

    // /cezasistemi yenile
    void reload(CommandSender sender) {
        plugin.service().run(() -> {
            boolean ok = plugin.reloadSettings();
            Settings s = plugin.settings();
            Messages.send(sender, ok
                    ? s.msg("yenilendi", "kategori", s.categories().size(), "sebep", s.reasonCount(), "uyari", s.warnReasons().size())
                    : s.msg("yenileme-hatasi"));
            return null;
        });
    }

    static Result store(YamlConfiguration y, String path, String key, String field, String raw, Object stored, Settings s) {
        if (stored == INVALID) return Result.fail(s.msg("gecersiz-deger", "deger", raw));
        y.set(path + "." + field, stored);
        Object display = stored == null ? "yok" : stored;
        if ("isim".equals(field) || "mesaj".equals(field)) display = s.configText((String) display);
        return Result.ok(s.msg("ayar-guncellendi", "hedef", key, "alan", field, "deger", display));
    }

    static Result invalidField(String field, List<String> valid, Settings s) {
        return Result.fail(s.msg("gecersiz-alan", "alan", field, "gecerli", String.join(", ", valid)));
    }

    static String lastSegment(String path) {
        return path.substring(path.lastIndexOf('.') + 1);
    }

    static Object aliasList(String value, String ownKey, Function<String, String> ownerOf) {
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

    static boolean isNone(String value) {
        String v = Text.fold(value);
        return v.isEmpty() || v.equals("yok") || v.equals("-");
    }

    static Object validDuration(String value) {
        return Text.parseDuration(value) != null ? value : INVALID;
    }
}
