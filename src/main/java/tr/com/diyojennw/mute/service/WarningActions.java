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
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/** Uyarıyı kaydeder, eşik dolduğunda susturmayı başlatır ve bekleyen uyarıları gösterir. */
final class WarningActions {
    private static final long JOIN_SCREEN_DELAY_TICKS = 40;

    private final DiyojenMute plugin;
    private final PunishmentNotifications notifications;
    private final ScreenPresenter screens;

    private final MuteActions mutes;

    WarningActions(DiyojenMute plugin, PunishmentNotifications notifications, ScreenPresenter screens, MuteActions mutes) {
        this.plugin = plugin;
        this.notifications = notifications;
        this.screens = screens;
        this.mutes = mutes;
    }

    private MuteService service() {
        return plugin.service();
    }

    void warnBeforeMute(CommandSender sender, Target target, Reason reason, Decision decision, String note,
                        long now, Settings s, boolean newPlayer) throws SQLException {
        Component reasonName = s.configText(reason.name());
        service().save(new Punishment(0, target.uuid(), target.name(), Type.UYARI, reason.key(), reason.categoryKey(),
                Messages.plain(reasonName), sender.getName(), note, now, now, null, 0, target.online() != null));
        Messages.send(sender, s.msg("uyari-yetkili", "oyuncu", target.name(), "sebep", reasonName, "sure", Text.formatDuration(decision.duration())));
        if (newPlayer) Messages.send(sender, s.msg("yeni-oyuncu-uyari", "sure", Text.formatDuration(s.newPlayerPlaytime())));
        if (target.online() == null) Messages.send(sender, s.msg("uyar-cevrimdisi"));
        notifications.notifyStaff(s.msg("bildirim-uyari", "yetkili", sender.getName(), "oyuncu", target.name(), "sebep", reasonName), sender);
        if (target.online() != null) {
            WarnReason linked = s.warnLinkedTo(reason.key()); // varsa aynı konudaki uyarının açıklaması gösterilir
            Component message = linked == null ? Component.empty() : s.configText(linked.message());
            Messages.send(target.online(), s.msg("uyarildin", "sebep", reasonName, "yetkili", sender.getName()));
            if (!Messages.plain(message).isBlank()) Messages.send(target.online(), s.msg("uyari-aciklama", "mesaj", message));
            screens.showWarning(target.online(), s.warnScreen(), 0, reasonName, sender.getName(), message, 1, "-");
        }
    }

    boolean warn(CommandSender sender, Target target, WarnReason w, String note, Settings s) throws SQLException {
        long now = System.currentTimeMillis();
        List<Punishment> history = service().history(target.uuid());
        if (mutes.rejectIfMuted(sender, target, history, now, s)) return false;
        int count = PenaltyCalculator.activeWarnings(history, w, s, now).size() + 1;
        boolean online = target.online() != null;
        String threshold = w.mutes() ? String.valueOf(w.threshold()) : "-";
        Component reasonName = s.configText(w.name());

        service().save(new Punishment(0, target.uuid(), target.name(), Type.UYARI, w.key(), Punishment.WARN_CATEGORY,
                Messages.plain(reasonName), sender.getName(), note, now, now, null, 0, online));
        notifications.notifyStaff(s.msg("bildirim-uyar", "yetkili", sender.getName(), "oyuncu", target.name(), "sebep", reasonName, "sayi", count, "esik", threshold), sender);

        Reason mute = w.mutes() ? s.findReasonByKey(w.muteReasonKey()) : null;
        if (mute != null && count >= w.threshold()) {
            // Sınır doldu → bağlı mute sebebi uygulanır (süre mute sisteminin tekrar kurallarıyla hesaplanır)
            Decision d = PenaltyCalculator.decide(history, mute, s, now, false);
            String autoNote = Messages.plain(s.msg("otomatik-mute-notu", "esik", w.threshold(), "sebep", reasonName));
            if (online) Messages.send(target.online(), s.msg("uyari-sinir-doldu", "esik", w.threshold(), "sebep", reasonName));
            mutes.applyMute(sender, target, mute, d, autoNote, history, now, s, w);
            return true; // uyarı kaydedildi (mute "engelle" modunda reddedilmiş olsa bile)
        }

        Component next = Component.empty();
        if (mute != null) {
            int left = w.threshold() - count;
            next = left == 1
                    ? s.msg("uyari-sonraki-mute", "sure", Text.formatDuration(PenaltyCalculator.decide(history, mute, s, now, false).duration()))
                    : s.msg("uyari-kalan", "kalan", left);
        }
        Messages.send(sender, s.msg("uyar-yetkili", "oyuncu", target.name(), "sebep", reasonName, "sayi", count, "esik", threshold));
        if (!online) {
            Messages.send(sender, s.msg("uyar-cevrimdisi"));
            return true;
        }
        Component message = s.configText(w.message());
        Messages.send(target.online(), s.msg("uyarildin-detay", "yetkili", sender.getName(), "sebep", reasonName, "mesaj", message,
                "sayi", count, "esik", threshold, "sonraki", next));
        screens.showWarning(target.online(), s.warnScreen(), 0, reasonName, sender.getName(), message, count, threshold);
        return true;
    }

    void showUnseenWarnings(Player player, Settings s) {
        List<Punishment> unseen = service().cached(player.getUniqueId()).stream()
                .filter(p -> p.type() == Type.UYARI && !p.seen() && !p.removed()).toList();
        if (unseen.isEmpty()) return;

        SimpleDateFormat dates = new SimpleDateFormat(s.dateFormat());
        Messages.send(player, s.msg("uyari-giriste-baslik", "sayi", unseen.size()));
        for (Punishment p : unseen) {
            Messages.send(player, s.msg("uyari-giriste-satir", "sebep", s.punishmentReason(p), "yetkili", p.staff(),
                    "tarih", dates.format(new Date(p.start())), "mesaj", messageOf(p, s)));
        }
        Punishment latest = unseen.get(unseen.size() - 1);
        screens.showWarning(player, s.warnScreen(), JOIN_SCREEN_DELAY_TICKS, s.punishmentReason(latest),
                latest.staff(), messageOf(latest, s), unseen.size(), "-");
        service().run(() -> {
            for (Punishment p : unseen) service().markSeen(p);
            return null;
        });
    }

    private static Component messageOf(Punishment warning, Settings s) {
        WarnReason w = warning.isWarnCommand() ? s.warnReasons().get(warning.reasonKey()) : s.warnLinkedTo(warning.reasonKey());
        return w == null ? Component.empty() : s.configText(w.message());
    }
}
