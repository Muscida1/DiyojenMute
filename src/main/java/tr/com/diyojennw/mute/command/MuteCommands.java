package tr.com.diyojennw.mute.command;

import tr.com.diyojennw.mute.service.Punisher.Target;
import tr.com.diyojennw.mute.model.Punishment.Type;
import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Category;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.service.ActionLock;
import tr.com.diyojennw.mute.service.PenaltyCalculator;
import tr.com.diyojennw.mute.service.Punisher;
import tr.com.diyojennw.mute.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

import java.text.SimpleDateFormat;
import java.util.*;

/** Susturma komutları: /sustur, /msustur, /susturkaldir, /cezagecmisi */
public final class MuteCommands extends BaseCommand {

    private static final List<String> DURATION_HINTS = List.of("10dk", "30dk", "1sa", "2sa", "12sa", "1g", "3g", "7g", "sinirsiz");

    private final Punisher punisher;

    public MuteCommands(DiyojenMute plugin) {
        super(plugin);
        this.punisher = plugin.punisher();
    }

    @Override
    protected String permission(String command) {
        return switch (command) {
            case "sustur" -> "diyojenmute.sustur";
            case "msustur" -> "diyojenmute.msustur";
            case "susturkaldir" -> "diyojenmute.kaldir";
            default -> "diyojenmute.gecmis"; // cezagecmisi
        };
    }

    @Override
    protected void execute(CommandSender sender, String command, String[] args, Settings s) {
        switch (command) {
            case "sustur" -> mute(sender, args, s);
            case "msustur" -> manualMute(sender, args, s);
            case "susturkaldir" -> unmute(sender, args, s);
            default -> history(sender, args, s);
        }
    }

    @Override
    protected List<String> suggestions(CommandSender sender, String command, String[] args, Settings s) {
        if (args.length == 1) return playerNames();
        if (args.length != 2) return List.of();
        return switch (command) {
            case "sustur" -> s.categories.values().stream().flatMap(c -> c.reasons().values().stream())
                    .filter(r -> r.permission() == null || sender.hasPermission(r.permission())).map(Reason::key).toList();
            case "msustur" -> DURATION_HINTS;
            default -> List.of();
        };
    }

    @Override
    protected boolean matchesDisplayName(String command, String[] args, Settings s, String key, String prefix) {
        if (!command.equals("sustur") || args.length != 2) return false;
        Reason reason = s.findReasonByKey(key);
        return Text.fold(Messages.plain(s.configText(reason.name()))).startsWith(prefix);
    }

    // ===================== /sustur <oyuncu> <sebep> [not] =====================

    private void mute(CommandSender sender, String[] args, Settings s) {
        if (args.length < 2) {
            Settings.send(sender, s.msg("kullanim-sustur"));
            sendReasonList(sender, s);
            return;
        }
        Target target = punisher.resolve(sender, args[0], s);
        if (target == null || Punisher.isExempt(sender, target, s)) return;

        Reason reason = s.findReason(args[1]);
        if (reason == null) {
            Settings.send(sender, s.msg("sebep-bulunamadi", "girdi", args[1]));
            return;
        }
        if (reason.permission() != null && !sender.hasPermission(reason.permission())) {
            Settings.send(sender, s.msg("sebep-yetki-yok", "sebep", s.configText(reason.name())));
            return;
        }
        ActionLock.Holder lock = plugin.actionLock().claim(sender, target, s);
        if (lock == null) return; // başka bir yetkili az önce işlem yaptı
        String note = join(args, 2);
        async(sender, s, () -> {
            if (!punisher.reasonMute(sender, target, reason, note, s)) plugin.actionLock().giveBack(target.uuid(), lock);
        });
    }

    private void sendReasonList(CommandSender sender, Settings s) {
        for (Category c : s.categories.values()) {
            List<Reason> usable = c.reasons().values().stream()
                    .filter(r -> r.permission() == null || sender.hasPermission(r.permission())).toList();
            if (usable.isEmpty()) continue;
            Settings.send(sender, s.msg("sebep-listesi-baslik", "kategori", s.configText(c.name())));
            for (Reason r : usable) {
                Settings.send(sender, s.msg("sebep-listesi-satir", "anahtar", r.key(), "sebep", s.configText(r.name()), "sure", Text.formatDuration(r.duration()),
                        "tekrar", r.repeat().describe(), "uyari", r.warnFirst() ? s.msg("sebep-listesi-uyari") : ""));
            }
        }
    }

    // ===================== /msustur <oyuncu> <süre> [sebep] =====================

    private void manualMute(CommandSender sender, String[] args, Settings s) {
        if (args.length < 2) {
            Settings.send(sender, s.msg("kullanim-msustur"));
            return;
        }
        Target target = punisher.resolve(sender, args[0], s);
        if (target == null || Punisher.isExempt(sender, target, s)) return;

        Long duration = Text.parseDuration(args[1]);
        if (duration == null) {
            Settings.send(sender, s.msg("gecersiz-sure", "girdi", args[1]));
            return;
        }
        long limit = s.manualLimit(sender);
        if (limit != Text.PERMANENT && (duration == Text.PERMANENT || duration > limit)) {
            Settings.send(sender, s.msg("limit-asildi", "limit", Text.formatDuration(limit)));
            return;
        }
        ActionLock.Holder lock = plugin.actionLock().claim(sender, target, s);
        if (lock == null) return;
        String reasonText = args.length > 2 ? join(args, 2) : "-";
        async(sender, s, () -> {
            if (!punisher.manualMute(sender, target, duration, reasonText, s)) plugin.actionLock().giveBack(target.uuid(), lock);
        });
    }

    // ===================== /susturkaldir <oyuncu> [not] =====================

    private void unmute(CommandSender sender, String[] args, Settings s) {
        if (args.length < 1) {
            Settings.send(sender, s.msg("kullanim-kaldir"));
            return;
        }
        Target target = punisher.resolve(sender, args[0], s);
        if (target == null) return;

        async(sender, s, () -> {
            long now = System.currentTimeMillis();
            List<Punishment> active = plugin.service().history(target.uuid()).stream().filter(p -> p.isActiveMute(now)).toList();
            if (active.isEmpty()) {
                Settings.send(sender, s.msg("susturulmamis", "oyuncu", target.name()));
                return;
            }
            for (Punishment p : active) plugin.service().markRemoved(p, sender.getName(), now);
            plugin.actionLock().release(target.uuid());
            Settings.send(sender, s.msg("kaldir-yetkili", "oyuncu", target.name()));
            Settings.send(target.online(), s.msg("susturman-kaldirildi", "yetkili", sender.getName()));
            punisher.notifyStaff(s, s.msg("bildirim-kaldir", "yetkili", sender.getName(), "oyuncu", target.name()), sender);
        });
    }

    // ===================== /cezagecmisi <oyuncu> [sayfa] =====================

    private void history(CommandSender sender, String[] args, Settings s) {
        if (args.length < 1) {
            Settings.send(sender, s.msg("kullanim-gecmis"));
            return;
        }
        Target target = punisher.resolve(sender, args[0], s);
        if (target == null) return;
        int page = args.length > 1 ? parsePage(args[1]) : 1;

        async(sender, s, () -> {
            long now = System.currentTimeMillis();
            List<Punishment> all = plugin.service().history(target.uuid());
            if (all.isEmpty()) {
                Settings.send(sender, s.msg("gecmis-bos", "oyuncu", target.name()));
                return;
            }
            List<Punishment> newestFirst = new ArrayList<>(all);
            Collections.reverse(newestFirst);
            int pages = (newestFirst.size() + s.historyPageSize - 1) / s.historyPageSize;
            int current = Math.min(Math.max(page, 1), pages);
            SimpleDateFormat dates = new SimpleDateFormat(s.dateFormat);

            Settings.send(sender, s.msg("gecmis-baslik", "oyuncu", target.name(), "toplam", newestFirst.size(), "sayfa", current, "sayfalar", pages));
            for (Punishment p : newestFirst.subList((current - 1) * s.historyPageSize, Math.min(newestFirst.size(), current * s.historyPageSize))) {
                Component type = s.msg(switch (p.type()) { case SEBEPLI -> "tur-sebepli"; case MANUEL -> "tur-manuel"; case UYARI -> "tur-uyari"; });
                Component status = p.removed() ? s.msg("durum-kaldirildi", "kaldiran", p.removedBy())
                        : p.isActiveMute(now) ? s.msg("durum-aktif") : s.msg("durum-bitti");
                String duration = p.type() == Type.UYARI ? "" : p.permanent() ? Text.formatDuration(Text.PERMANENT) : Text.formatDuration(p.end() - p.start());
                Settings.send(sender, s.msg("gecmis-satir", "id", p.id(), "tarih", dates.format(new Date(p.start())), "tur", type,
                        "sebep", s.punishmentReason(p), "sure", duration, "yetkili", p.staff(), "durum", status, "not", p.note()));
            }
            // Süre hesabını etkileyen özet: kategori hafızası ve uyarı sayaçları
            for (Category c : s.categories.values()) {
                int count = PenaltyCalculator.remembered(all, c, s, now).size();
                if (count > 0) Settings.send(sender, s.msg("gecmis-hafiza", "kategori", s.configText(c.name()), "sayi", count));
            }
            for (WarnReason w : s.warnReasons.values()) {
                int count = PenaltyCalculator.activeWarnings(all, w, s, now).size();
                if (count > 0) Settings.send(sender, s.msg("gecmis-uyari-hafiza", "sebep", s.configText(w.name()), "sayi", count, "esik", w.mutes() ? w.threshold() : "-"));
            }
        });
    }

    private static int parsePage(String raw) {
        try { return Integer.parseInt(raw); } catch (NumberFormatException e) { return 1; }
    }
}
