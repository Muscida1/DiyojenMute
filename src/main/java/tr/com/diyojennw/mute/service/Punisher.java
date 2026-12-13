package tr.com.diyojennw.mute.service;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.service.PenaltyCalculator.Decision;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

/** Komutların ceza işlemlerini veritabanı iş parçacığında çağırdığı giriş noktası. */
public final class Punisher {
    private static final String PERM_EXEMPT = "diyojenmute.muaf";
    private static final long MILLIS_PER_STATISTIC_TICK = 50;

    public record Target(UUID uuid, String name, Player online, OfflinePlayer offline) {}

    private final DiyojenMute plugin;
    private final PunishmentNotifications notifications;
    private final MuteActions mutes;
    private final WarningActions warnings;

    public Punisher(DiyojenMute plugin) {
        this.plugin = plugin;
        this.notifications = new PunishmentNotifications(plugin);
        ScreenPresenter screens = new ScreenPresenter(plugin);
        this.mutes = new MuteActions(plugin, notifications, screens);
        this.warnings = new WarningActions(plugin, notifications, screens, mutes);
    }

    public Target resolve(CommandSender sender, String name, Settings s) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return new Target(online.getUniqueId(), online.getName(), online, online);
        OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(name);
        if (offline != null && offline.getName() != null) return new Target(offline.getUniqueId(), offline.getName(), null, offline);
        Messages.send(sender, s.msg("oyuncu-bulunamadi", "girdi", name));
        return null;
    }

    public Target resolveForPunishment(CommandSender sender, String name, Settings s) {
        Target target = resolve(sender, name, s);
        if (target == null || target.online() == null || !target.online().hasPermission(PERM_EXEMPT)) return target;
        Messages.send(sender, s.msg("muaf", "oyuncu", target.name()));
        return null;
    }

    public boolean reasonMute(CommandSender sender, Target target, Reason reason, String note, Settings s) throws SQLException {
        long now = System.currentTimeMillis();
        List<Punishment> history = plugin.service().history(target.uuid());
        if (mutes.rejectIfMuted(sender, target, history, now, s)) return false;
        boolean newPlayer = !reason.warnFirst() && isProtectedNewPlayer(target, reason, s);
        Decision d = PenaltyCalculator.decide(history, reason, s, now, reason.warnFirst() || newPlayer);

        if (!d.warnOnly()) return mutes.applyMute(sender, target, reason, d, note, history, now, s, null);
        warnings.warnBeforeMute(sender, target, reason, d, note, now, s, newPlayer);
        return true;
    }

    private static boolean isProtectedNewPlayer(Target target, Reason reason, Settings s) {
        if (!s.newPlayerProtection() || s.newPlayerExcluded().contains(reason.key()) || target.offline() == null) return false;
        try {
            long playedMs = target.offline().getStatistic(Statistic.PLAY_ONE_MINUTE) * MILLIS_PER_STATISTIC_TICK;
            return playedMs < s.newPlayerPlaytime();
        } catch (Exception e) {
            return false; // istatistik okunamazsa koruma uygulanmaz
        }
    }

    public boolean manualMute(CommandSender sender, Target target, long duration, String reasonText, Settings s) throws SQLException {
        return mutes.manualMute(sender, target, duration, reasonText, s);
    }

    public boolean warn(CommandSender sender, Target target, WarnReason reason, String note, Settings s) throws SQLException {
        return warnings.warn(sender, target, reason, note, s);
    }

    public void showUnseenWarnings(Player player, Settings s) {
        warnings.showUnseenWarnings(player, s);
    }

    public void notifyStaff(Component message, CommandSender exclude) {
        notifications.notifyStaff(message, exclude);
    }
}
