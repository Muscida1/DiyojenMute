package tr.com.diyojennw.mute.service;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Punishment.Type;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.service.PenaltyCalculator.Decision;
import tr.com.diyojennw.mute.service.Punisher.Target;
import tr.com.diyojennw.mute.storage.MuteService;
import tr.com.diyojennw.mute.util.Text;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Susturma kararını tek veritabanı iş parçacığında kaydeder. */
final class MuteActions {
    private final DiyojenMute plugin;
    private final PunishmentNotifications notifications;
    private final ScreenPresenter screens;

    MuteActions(DiyojenMute plugin, PunishmentNotifications notifications, ScreenPresenter screens) {
        this.plugin = plugin;
        this.notifications = notifications;
        this.screens = screens;
    }

    private MuteService service() {
        return plugin.service();
    }

    boolean manualMute(CommandSender sender, Target target, long duration, String reasonText, Settings s) throws SQLException {
        long now = System.currentTimeMillis();
        Long start = startTime(sender, target, service().history(target.uuid()), now, s);
        if (start == null) return false;
        long end = duration == Text.PERMANENT ? Text.PERMANENT : start + duration;
        service().save(new Punishment(0, target.uuid(), target.name(), Type.MANUEL, "manuel", "",
                reasonText, sender.getName(), "", start, end, null, 0, true));

        String formatted = Text.formatDuration(duration);
        Messages.send(sender, s.msg("msustur-yetkili", "oyuncu", target.name(), "sure", formatted, "sebep", reasonText));
        notifyExtension(sender, start, end, now, formatted, end == Text.PERMANENT, s);
        notifications.announceMute(s, sender, target, formatted, reasonText);
        return true;
    }

    boolean applyMute(CommandSender sender, Target target, Reason reason, Decision d, String note,
                      List<Punishment> history, long now, Settings s, WarnReason fromWarning) throws SQLException {
        Long start = startTime(sender, target, history, now, s);
        if (start == null) return false;
        long end = d.permanent() ? Text.PERMANENT : start + d.duration();
        Component reasonName = s.configText(reason.name());
        service().save(new Punishment(0, target.uuid(), target.name(), Type.SEBEPLI, reason.key(), reason.categoryKey(),
                Messages.plain(reasonName), sender.getName(), note, start, end, null, 0, true));

        String duration = Text.formatDuration(d.duration());
        if (fromWarning == null) {
            Messages.send(sender, s.msg("sustur-yetkili", "oyuncu", target.name(), "sure", duration, "sebep", reasonName,
                    "temel", Text.formatDuration(d.baseDuration()), "ayni", d.sameCount(), "farkli", d.otherCount()));
        } else {
            Messages.send(sender, s.msg("uyar-otomatik-mute-yetkili", "oyuncu", target.name(), "esik", fromWarning.threshold(),
                    "uyari", s.configText(fromWarning.name()), "sebep", reasonName, "sure", duration));
        }
        notifyExtension(sender, start, end, now, duration, d.permanent(), s);
        notifications.announceMute(s, sender, target, duration, reasonName);
        if (fromWarning != null && target.online() != null) {
            screens.show(target.online(), s.muteScreen(), 0, "sebep", reasonName, "sure", duration, "yetkili", sender.getName());
        }
        return true;
    }

    boolean rejectIfMuted(CommandSender sender, Target target, List<Punishment> history, long now, Settings s) {
        if (s.activeMuteMode() != Settings.ActiveMuteMode.BLOCK) return false;
        Optional<Punishment> active = MuteService.activeMute(history, now);
        if (active.isEmpty()) return false;
        notifyAlreadyMuted(sender, target, active.get(), now, s);
        return true;
    }

    // Önceki işlem aynı iş parçacığında kaydedildiğinden ikinci komut etkin cezayı görür.
    private Long startTime(CommandSender sender, Target target, List<Punishment> history, long now, Settings s) {
        Optional<Punishment> active = MuteService.activeMute(history, now);
        if (active.isEmpty()) return now;
        if (s.activeMuteMode() == Settings.ActiveMuteMode.BLOCK || active.get().permanent()) {
            notifyAlreadyMuted(sender, target, active.get(), now, s);
            return null;
        }
        return active.get().end();
    }

    private static void notifyAlreadyMuted(CommandSender sender, Target target, Punishment active, long now, Settings s) {
        Messages.send(sender, s.msg("zaten-susturulmus", "oyuncu", target.name(), "kalan", active.remainingText(now),
                "yetkili", active.staff(), "sebep", s.punishmentReason(active)));
    }

    private static void notifyExtension(CommandSender sender, long start, long end, long now, String duration, boolean permanent, Settings s) {
        if (start > now) {
            Messages.send(sender, s.msg("sustur-sona-eklendi", "kalan", permanent ? duration : Text.formatDuration(end - now)));
        }
    }
}
