package com.diyojen.mute;

import com.diyojen.mute.Punisher.Target;
import com.diyojen.mute.Settings.Reason;
import com.diyojen.mute.Settings.WarnReason;
import org.bukkit.command.CommandSender;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/** Uyarı komutları: /uyar, /uyarikaldir (+ aynı oyuncuya art arda uyarı atılmasını engelleyen bekleme süresi) */
final class WarnCommands extends BaseCommand {

    private final Punisher punisher;

    /** Oyuncu → son uyarı. Bekleme süresi dolmadan başka bir yetkili aynı oyuncuyu uyaramaz. */
    private record LastWarn(long time, String staff) {}
    private final Map<UUID, LastWarn> lastWarns = new ConcurrentHashMap<>();

    WarnCommands(DiyojenMute plugin) {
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
        return s.warnReasons.values().stream()
                .filter(w -> w.permission() == null || sender.hasPermission(w.permission()))
                .map(WarnReason::key).toList();
    }

    // ===================== /uyar <oyuncu> <sebep> [not] =====================

    private void warn(CommandSender sender, String[] args, Settings s) {
        if (args.length < 2) {
            Settings.send(sender, s.msg("kullanim-uyar"));
            sendWarnReasonList(sender, s);
            return;
        }
        Target target = punisher.resolve(sender, args[0], s);
        if (target == null || Punisher.isExempt(sender, target, s)) return;

        WarnReason reason = s.findWarnReason(args[1]);
        if (reason == null) {
            Settings.send(sender, s.msg("uyari-sebep-bulunamadi", "girdi", args[1]));
            return;
        }
        if (reason.permission() != null && !sender.hasPermission(reason.permission())) {
            Settings.send(sender, s.msg("sebep-yetki-yok", "sebep", reason.name()));
            return;
        }
        if (!claimCooldown(sender, target, s)) return;

        String note = join(args, 2);
        async(sender, s, () -> punisher.warn(sender, target, reason, note, s));
    }

    /**
     * Oyuncu son "bekleme-suresi" içinde uyarıldıysa reddeder; değilse bekleme süresini bu yetkili adına başlatır.
     * compute() atomik olduğu için aynı anda yazan iki yetkiliden yalnızca biri geçer.
     */
    private boolean claimCooldown(CommandSender sender, Target target, Settings s) {
        long now = System.currentTimeMillis();
        AtomicReference<LastWarn> blocking = new AtomicReference<>();
        lastWarns.compute(target.uuid(), (uuid, last) -> {
            if (last != null && now - last.time() < s.warnCooldown) {
                blocking.set(last);
                return last;
            }
            return new LastWarn(now, sender.getName());
        });
        LastWarn last = blocking.get();
        if (last == null) return true;
        long secondsLeft = (s.warnCooldown - (now - last.time()) + 999) / 1000;
        Settings.send(sender, s.msg("uyari-bekleme", "oyuncu", target.name(), "yetkili", last.staff(),
                "gecen", (now - last.time()) / 1000, "kalan", secondsLeft));
        return false;
    }

    private void sendWarnReasonList(CommandSender sender, Settings s) {
        Settings.send(sender, s.msg("uyari-listesi-baslik"));
        for (WarnReason w : s.warnReasons.values()) {
            if (w.permission() != null && !sender.hasPermission(w.permission())) continue;
            Reason mute = w.mutes() ? s.findReasonByKey(w.muteReasonKey()) : null;
            Settings.send(sender, mute == null
                    ? s.msg("uyari-listesi-satir-mutesiz", "anahtar", w.key(), "sebep", w.name())
                    : s.msg("uyari-listesi-satir", "anahtar", w.key(), "sebep", w.name(), "esik", w.threshold(), "mute", mute.name()));
        }
    }

    // ===================== /uyarikaldir <oyuncu> [sebep] =====================

    private void unwarn(CommandSender sender, String[] args, Settings s) {
        if (args.length < 1) {
            Settings.send(sender, s.msg("kullanim-uyarikaldir"));
            return;
        }
        Target target = punisher.resolve(sender, args[0], s);
        if (target == null) return;
        WarnReason only = args.length > 1 ? s.findWarnReason(args[1]) : null;
        if (args.length > 1 && only == null) {
            Settings.send(sender, s.msg("uyari-sebep-bulunamadi", "girdi", args[1]));
            return;
        }

        async(sender, s, () -> {
            long now = System.currentTimeMillis();
            List<Punishment> history = plugin.service().history(target.uuid());
            List<Punishment> counted = new ArrayList<>();
            for (WarnReason w : s.warnReasons.values()) {
                if (only == null || only == w) counted.addAll(PenaltyCalculator.activeWarnings(history, w, s, now));
            }
            if (counted.isEmpty()) {
                Settings.send(sender, s.msg("uyari-yok", "oyuncu", target.name()));
                return;
            }
            for (Punishment p : counted) plugin.service().markRemoved(p, sender.getName(), now);
            lastWarns.remove(target.uuid());
            Settings.send(sender, s.msg("uyari-kaldir-yetkili", "oyuncu", target.name(), "sayi", counted.size()));
            punisher.notifyStaff(s, s.msg("bildirim-uyari-kaldir", "yetkili", sender.getName(), "oyuncu", target.name(), "sayi", counted.size()), sender);
        });
    }
}
