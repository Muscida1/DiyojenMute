package tr.com.diyojennw.mute.command;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.service.ActionLock;
import tr.com.diyojennw.mute.service.PenaltyCalculator;
import tr.com.diyojennw.mute.service.Punisher;
import tr.com.diyojennw.mute.service.Punisher.Target;
import tr.com.diyojennw.mute.util.Text;

import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;

/** Uyarı komutları: /uyar, /uyarikaldir */
public final class WarnCommands extends BaseCommand {

    private final Punisher punisher;

    public WarnCommands(DiyojenMute plugin) {
        super(plugin);
        this.punisher = plugin.punisher();
    }

    @Override
    protected String permission(String command) {
        return command.equals("uyar") ? "diyojenmute.uyar" : "diyojenmute.uyarikaldir";
    }

    @Override
    protected void execute(CommandSender sender, String command, String[] args, Settings s) {
        if (command.equals("uyar")) warn(sender, args, s);
        else unwarn(sender, args, s);
    }

    @Override
    protected List<String> suggestions(CommandSender sender, String command, String[] args, Settings s) {
        if (args.length == 1) return playerNames();
        if (args.length != 2) return List.of();
        return s.warnReasons().values().stream()
                .filter(w -> canUse(sender, w.permission()))
                .map(WarnReason::key).toList();
    }

    @Override
    protected boolean matchesDisplayName(String command, String[] args, Settings s, String key, String prefix) {
        if (args.length != 2) return false;
        WarnReason reason = s.warnReasons().get(key);
        return Text.fold(Messages.plain(s.configText(reason.name()))).startsWith(prefix);
    }

    private void warn(CommandSender sender, String[] args, Settings s) {
        if (args.length < 2) {
            Messages.send(sender, s.msg("kullanim-uyar"));
            sendWarnReasonList(sender, s);
            return;
        }
        Target target = punisher.resolveForPunishment(sender, args[0], s);
        if (target == null) return;

        WarnReason reason = s.findWarnReason(args[1]);
        if (reason == null) {
            Messages.send(sender, s.msg("uyari-sebep-bulunamadi", "girdi", args[1]));
            return;
        }
        if (!canUse(sender, reason.permission())) {
            Messages.send(sender, s.msg("sebep-yetki-yok", "sebep", s.configText(reason.name())));
            return;
        }
        ActionLock.Holder lock = plugin.actionLock().claim(sender, target, s);
        if (lock == null) return; // başka bir yetkili az önce işlem yaptı

        String note = join(args, 2);
        async(sender, s, () -> {
            if (!punisher.warn(sender, target, reason, note, s)) plugin.actionLock().giveBack(target.uuid(), lock);
        });
    }

    private void sendWarnReasonList(CommandSender sender, Settings s) {
        Messages.send(sender, s.msg("uyari-listesi-baslik"));
        for (WarnReason w : s.warnReasons().values()) {
            if (!canUse(sender, w.permission())) continue;
            Reason mute = w.mutes() ? s.findReasonByKey(w.muteReasonKey()) : null;
            Messages.send(sender, mute == null
                    ? s.msg("uyari-listesi-satir-mutesiz", "anahtar", w.key(), "sebep", s.configText(w.name()))
                    : s.msg("uyari-listesi-satir", "anahtar", w.key(), "sebep", s.configText(w.name()), "esik", w.threshold(), "mute", s.configText(mute.name())));
        }
    }

    private void unwarn(CommandSender sender, String[] args, Settings s) {
        if (args.length < 1) {
            Messages.send(sender, s.msg("kullanim-uyarikaldir"));
            return;
        }
        Target target = punisher.resolve(sender, args[0], s);
        if (target == null) return;
        WarnReason only = args.length > 1 ? s.findWarnReason(args[1]) : null;
        if (args.length > 1 && only == null) {
            Messages.send(sender, s.msg("uyari-sebep-bulunamadi", "girdi", args[1]));
            return;
        }

        async(sender, s, () -> {
            long now = System.currentTimeMillis();
            List<Punishment> history = plugin.service().history(target.uuid());
            List<Punishment> counted = new ArrayList<>();
            for (WarnReason w : s.warnReasons().values()) {
                if (only == null || only == w) counted.addAll(PenaltyCalculator.activeWarnings(history, w, s, now));
            }
            if (counted.isEmpty()) {
                Messages.send(sender, s.msg("uyari-yok", "oyuncu", target.name()));
                return;
            }
            for (Punishment p : counted) plugin.service().markRemoved(p, sender.getName(), now);
            plugin.actionLock().release(target.uuid());
            Messages.send(sender, s.msg("uyari-kaldir-yetkili", "oyuncu", target.name(), "sayi", counted.size()));
            punisher.notifyStaff(s.msg("bildirim-uyari-kaldir", "yetkili", sender.getName(), "oyuncu", target.name(), "sayi", counted.size()), sender);
        });
    }
}
