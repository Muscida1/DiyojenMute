package tr.com.diyojennw.mute.config;

import tr.com.diyojennw.mute.model.Category;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.util.Text;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** Yenilemede tek parça olarak değiştirilen ayarlar. */
public final class Settings {
    public enum ActiveMuteMode { EXTEND, BLOCK }

    record General(long forgetAfter, ActiveMuteMode activeMuteMode, long actionCooldown, long mutedMessageCooldown,
                   boolean countRemoved, boolean notifyOnJoin, boolean broadcast, Set<String> blockedCommands,
                   int historyPageSize, String dateFormat) {
        General {
            blockedCommands = Set.copyOf(blockedCommands);
        }
    }

    record Warnings(long warnForget, Screen warnScreen, Screen muteScreen, boolean newPlayerProtection,
                    long newPlayerPlaytime, Set<String> newPlayerExcluded) {
        Warnings {
            newPlayerExcluded = Set.copyOf(newPlayerExcluded);
        }
    }

    private final Messages messages;
    private final General general;
    private final Warnings warnings;
    private final Map<String, Category> categories;
    private final Map<String, Reason> reasonLookup;
    private final Map<String, Long> manualLimits;
    private final Map<String, WarnReason> warnReasons;
    private final Map<String, WarnReason> warnLookup;
    private final boolean hadErrors;

    Settings(Messages messages, General general, Warnings warnings, Map<String, Category> categories,
             Map<String, Reason> reasonLookup, Map<String, Long> manualLimits, Map<String, WarnReason> warnReasons,
             Map<String, WarnReason> warnLookup, boolean hadErrors) {
        this.messages = messages;
        this.general = general;
        this.warnings = warnings;
        // Tab önerileri ve bağlı uyarı seçimi dosya sırasına bağlıdır.
        this.categories = orderedCopy(categories);
        this.reasonLookup = Map.copyOf(reasonLookup);
        this.manualLimits = orderedCopy(manualLimits);
        this.warnReasons = orderedCopy(warnReasons);
        this.warnLookup = Map.copyOf(warnLookup);
        this.hadErrors = hadErrors;
    }

    private static <V> Map<String, V> orderedCopy(Map<String, V> source) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }

    public static Settings load(ConfigurationSection config, ConfigurationSection reasonsFile, ConfigurationSection warnsFile, Logger log) {
        return new SettingsReader().read(config, reasonsFile, warnsFile, log);
    }

    public Map<String, Category> categories() { return categories; }
    public Map<String, WarnReason> warnReasons() { return warnReasons; }
    public boolean hadErrors() { return hadErrors; }

    public long forgetAfter() { return general.forgetAfter(); }
    public ActiveMuteMode activeMuteMode() { return general.activeMuteMode(); }
    public long actionCooldown() { return general.actionCooldown(); }
    public long mutedMessageCooldown() { return general.mutedMessageCooldown(); }
    public boolean countRemoved() { return general.countRemoved(); }
    public boolean notifyOnJoin() { return general.notifyOnJoin(); }
    public boolean broadcast() { return general.broadcast(); }
    public Set<String> blockedCommands() { return general.blockedCommands(); }
    public int historyPageSize() { return general.historyPageSize(); }
    public String dateFormat() { return general.dateFormat(); }
    public long warnForget() { return warnings.warnForget(); }
    public Screen warnScreen() { return warnings.warnScreen(); }
    public Screen muteScreen() { return warnings.muteScreen(); }
    public boolean newPlayerProtection() { return warnings.newPlayerProtection(); }
    public long newPlayerPlaytime() { return warnings.newPlayerPlaytime(); }
    public Set<String> newPlayerExcluded() { return warnings.newPlayerExcluded(); }

    /** Komutta yazılan sebebi bulur (anahtar, isim veya takma ad). */
    public Reason findReason(String input) {
        return reasonLookup.get(Text.compact(input));
    }

    public boolean isNameTaken(String name) {
        return reasonLookup.containsKey(Text.compact(name));
    }

    public Category category(String key) {
        return categories.get(key);
    }

    /** Bir kaydın şu anki kategorisi (sebep sonradan taşındıysa yeni yerini esas alır). */
    public String categoryOf(Punishment p) {
        Reason r = findReasonByKey(p.reasonKey());
        return r != null ? r.categoryKey() : p.categoryKey();
    }

    public Reason findReasonByKey(String key) {
        for (Category c : categories.values()) {
            Reason r = c.reasons().get(key);
            if (r != null) return r;
        }
        return null;
    }

    /** /uyar'da yazılan sebebi bulur (anahtar, isim veya takma ad). */
    public WarnReason findWarnReason(String input) {
        return warnLookup.get(Text.compact(input));
    }

    /** Bu mute sebebine bağlı ilk /uyar sebebi (açıklama mesajını ödünç almak için), yoksa null. */
    public WarnReason warnLinkedTo(String muteReasonKey) {
        return warnReasons.values().stream().filter(w -> muteReasonKey.equals(w.muteReasonKey())).findFirst().orElse(null);
    }

    public boolean isWarnNameTaken(String name) {
        return warnLookup.containsKey(Text.compact(name));
    }

    public int reasonCount() {
        return categories.values().stream().mapToInt(c -> c.reasons().size()).sum();
    }

    /** Yetkilinin /msustur ile verebileceği en uzun süre (rütbe izinlerine göre). */
    public long manualLimit(CommandSender sender) {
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

    // ---- Mesajlar (MiniMessage) ----

    /** config.yml > mesajlar.&lt;key&gt; → Component. Örn: msg("muaf", "oyuncu", "Ali") */
    public Component msg(String key, Object... placeholders) {
        return messages.get(key, placeholders);
    }

    /** Config'ten gelen herhangi bir MiniMessage metnini (ör. ekran başlığı) işler. */
    public Component render(String template, Object... placeholders) {
        return messages.render(template, placeholders);
    }

    public Component configText(String text) {
        return Messages.configText(text);
    }

    /** Kayıttaki adı korur. Aynı ad hâlâ ayarlarda varsa biçimini ayarlardan alır. */
    public Object punishmentReason(Punishment punishment) {
        String saved = punishment.reasonName();
        if (punishment.type() == Punishment.Type.MANUEL) return saved;

        String configured;
        if (punishment.isWarnCommand()) {
            WarnReason warning = warnReasons.get(punishment.reasonKey());
            configured = warning == null ? null : warning.name();
        } else {
            Reason reason = findReasonByKey(punishment.reasonKey());
            configured = reason == null ? null : reason.name();
        }
        if (configured == null) return saved;

        Component name = configText(configured);
        // 1.3.0 kayıtları biçim etiketlerini de saklamış olabilir.
        return saved.equals(configured) || saved.equals(Messages.plain(name)) ? name : saved;
    }
}
