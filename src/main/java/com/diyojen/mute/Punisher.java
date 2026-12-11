package com.diyojen.mute;

import com.diyojen.mute.PenaltyCalculator.Decision;
import com.diyojen.mute.Punishment.Type;
import com.diyojen.mute.Settings.Reason;
import com.diyojen.mute.Settings.Screen;
import com.diyojen.mute.Settings.WarnReason;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Ceza ve uyarı akışlarının tek yeri: /sustur, /uyar, otomatik mute, ekran gösterimi ve bildirimler.
 * "DB iş parçacığında" yazan metotlar yalnızca MuteService.run(...) içinden çağrılır.
 */
final class Punisher {

    static final String PERM_NOTIFY = "diyojenmute.bildirim";
    static final String PERM_EXEMPT = "diyojenmute.muaf";

    /** Komutun hedef aldığı oyuncu. online/offline: çevrimiçiyse Player, değilse sunucunun önbelleğindeki kayıt. */
    record Target(UUID uuid, String name, Player online, OfflinePlayer offline) {}

    private final DiyojenMute plugin;

    Punisher(DiyojenMute plugin) {
        this.plugin = plugin;
    }

    private MuteService service() {
        return plugin.service();
    }

    // ===================== Hedef bulma =====================

    Target resolve(CommandSender sender, String name, Settings s) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return new Target(online.getUniqueId(), online.getName(), online, online);
        OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(name);
        if (offline != null && offline.getName() != null) return new Target(offline.getUniqueId(), offline.getName(), null, offline);
        Settings.send(sender, s.msg("oyuncu-bulunamadi", "girdi", name));
        return null;
    }

    /** Muaf (diyojenmute.muaf) oyuncular susturulamaz/uyarılamaz. Yalnızca çevrimiçiyken kontrol edilebilir. */
    static boolean isExempt(CommandSender sender, Target target, Settings s) {
        if (target.online() == null || !target.online().hasPermission(PERM_EXEMPT)) return false;
        Settings.send(sender, s.msg("muaf", "oyuncu", target.name()));
        return true;
    }

    // ===================== /sustur (DB iş parçacığında) =====================

    /** @return bir şey uygulandıysa (mute veya uyarı) true; reddedildiyse false */
    boolean reasonMute(CommandSender sender, Target target, Reason reason, String note, Settings s) throws SQLException {
        long now = System.currentTimeMillis();
        List<Punishment> history = service().history(target.uuid());
        if (rejectIfMuted(sender, target, history, now, s)) return false;
        boolean newPlayer = !reason.warnFirst() && isProtectedNewPlayer(target, reason, s);
        Decision d = PenaltyCalculator.decide(history, reason, s, now, reason.warnFirst() || newPlayer);

        if (!d.warnOnly()) return applyMute(sender, target, reason, d, note, history, now, s, null);
        // Önce uyarı adımı ("once-uyari" sebepleri veya yeni oyuncu koruması)
        service().save(new Punishment(0, target.uuid(), target.name(), Type.UYARI, reason.key(), reason.categoryKey(),
                reason.name(), sender.getName(), note, now, now, null, 0, target.online() != null));
        Settings.send(sender, s.msg("uyari-yetkili", "oyuncu", target.name(), "sebep", reason.name(), "sure", Text.formatDuration(d.duration())));
        if (newPlayer) Settings.send(sender, s.msg("yeni-oyuncu-uyari", "sure", Text.formatDuration(s.newPlayerPlaytime)));
        if (target.online() == null) Settings.send(sender, s.msg("uyar-cevrimdisi"));
        notifyStaff(s, s.msg("bildirim-uyari", "yetkili", sender.getName(), "oyuncu", target.name(), "sebep", reason.name()), sender);
        if (target.online() != null) {
            WarnReason linked = s.warnLinkedTo(reason.key()); // varsa aynı konudaki uyarının açıklaması gösterilir
            String message = linked == null ? "" : linked.message();
            Settings.send(target.online(), s.msg("uyarildin", "sebep", reason.name(), "yetkili", sender.getName()));
            if (!message.isBlank()) Settings.send(target.online(), s.msg("uyari-aciklama", "mesaj", message));
            showScreen(target.online(), s.warnScreen, 0, "sebep", reason.name(), "yetkili", sender.getName(), "mesaj", message, "sayi", 1, "esik", "-");
        }
        return true;
    }

    /** Yeni oyuncu koruması: oynama süresi sınırın altındaysa ilk ceza uyarıya döner. */
    boolean isProtectedNewPlayer(Target target, Reason reason, Settings s) {
        if (!s.newPlayerProtection || s.newPlayerExcluded.contains(reason.key()) || target.offline() == null) return false;
        try {
            long playedMs = target.offline().getStatistic(Statistic.PLAY_ONE_MINUTE) * 50L; // istatistik tick cinsindendir
            return playedMs < s.newPlayerPlaytime;
        } catch (Exception e) {
            return false; // istatistik okunamazsa koruma uygulanmaz
        }
    }

    // ===================== /uyar (DB iş parçacığında) =====================

    /** @return uyarı kaydedildiyse true; oyuncu zaten susturulmuşsa false */
    boolean warn(CommandSender sender, Target target, WarnReason w, String note, Settings s) throws SQLException {
        long now = System.currentTimeMillis();
        List<Punishment> history = service().history(target.uuid());
        if (rejectIfMuted(sender, target, history, now, s)) return false;
        int count = PenaltyCalculator.activeWarnings(history, w, s, now).size() + 1;
        boolean online = target.online() != null;
        String threshold = w.mutes() ? String.valueOf(w.threshold()) : "-";

        service().save(new Punishment(0, target.uuid(), target.name(), Type.UYARI, w.key(), Punishment.WARN_CATEGORY,
                w.name(), sender.getName(), note, now, now, null, 0, online));
        notifyStaff(s, s.msg("bildirim-uyar", "yetkili", sender.getName(), "oyuncu", target.name(), "sebep", w.name(), "sayi", count, "esik", threshold), sender);

        Reason mute = w.mutes() ? s.findReasonByKey(w.muteReasonKey()) : null;
        if (mute != null && count >= w.threshold()) {
            // Sınır doldu → bağlı mute sebebi uygulanır (süre mute sisteminin tekrar kurallarıyla hesaplanır)
            Decision d = PenaltyCalculator.decide(history, mute, s, now, false);
            String autoNote = Text.stripColor(s.msg("otomatik-mute-notu", "esik", w.threshold(), "sebep", w.name()));
            if (online) Settings.send(target.online(), s.msg("uyari-sinir-doldu", "esik", w.threshold(), "sebep", w.name()));
            applyMute(sender, target, mute, d, autoNote, history, now, s, w);
            return true; // uyarı kaydedildi (mute "engelle" modunda reddedilmiş olsa bile)
        }

        String next = "";
        if (mute != null) {
            int left = w.threshold() - count;
            next = left == 1
                    ? s.msg("uyari-sonraki-mute", "sure", Text.formatDuration(PenaltyCalculator.decide(history, mute, s, now, false).duration()))
                    : s.msg("uyari-kalan", "kalan", left);
        }
        Settings.send(sender, s.msg("uyar-yetkili", "oyuncu", target.name(), "sebep", w.name(), "sayi", count, "esik", threshold));
        if (!online) {
            Settings.send(sender, s.msg("uyar-cevrimdisi"));
            return true;
        }
        Settings.send(target.online(), s.msg("uyarildin-detay", "yetkili", sender.getName(), "sebep", w.name(), "mesaj", w.message(),
                "sayi", count, "esik", threshold, "sonraki", next));
        showScreen(target.online(), s.warnScreen, 0, "sebep", w.name(), "yetkili", sender.getName(), "mesaj", w.message(), "sayi", count, "esik", threshold);
        return true;
    }

    // ===================== /msustur (DB iş parçacığında) =====================

    /** @return susturma uygulandıysa true */
    boolean manualMute(CommandSender sender, Target target, long duration, String reasonText, Settings s) throws SQLException {
        long now = System.currentTimeMillis();
        Long start = startTime(sender, target, service().history(target.uuid()), now, s);
        if (start == null) return false;
        long end = duration == Text.PERMANENT ? Text.PERMANENT : start + duration;
        service().save(new Punishment(0, target.uuid(), target.name(), Type.MANUEL, "manuel", "",
                reasonText, sender.getName(), "", start, end, null, 0, true));

        String formatted = Text.formatDuration(duration);
        Settings.send(sender, s.msg("msustur-yetkili", "oyuncu", target.name(), "sure", formatted, "sebep", reasonText));
        if (start > now) Settings.send(sender, s.msg("sustur-sona-eklendi", "kalan", end == Text.PERMANENT ? formatted : Text.formatDuration(end - now)));
        announceMute(s, sender, target, formatted, reasonText);
        return true;
    }

    // ===================== Susturma uygulama (ortak) =====================

    /**
     * Susturmayı kaydeder ve bildirir. Oyuncu zaten susturulmuşsa "uzat" modunda sona ekler, "engelle" modunda reddeder.
     *
     * @param fromWarning uyarı sınırından gelen otomatik mute ise o uyarı sebebi, değilse null
     */
    boolean applyMute(CommandSender sender, Target target, Reason reason, Decision d, String note,
                      List<Punishment> history, long now, Settings s, WarnReason fromWarning) throws SQLException {
        Long start = startTime(sender, target, history, now, s);
        if (start == null) return false;
        long end = d.permanent() ? Text.PERMANENT : start + d.duration();
        service().save(new Punishment(0, target.uuid(), target.name(), Type.SEBEPLI, reason.key(), reason.categoryKey(),
                reason.name(), sender.getName(), note, start, end, null, 0, true));

        String duration = Text.formatDuration(d.duration());
        if (fromWarning == null) {
            Settings.send(sender, s.msg("sustur-yetkili", "oyuncu", target.name(), "sure", duration, "sebep", reason.name(),
                    "temel", Text.formatDuration(d.baseDuration()), "ayni", d.sameCount(), "farkli", d.otherCount()));
        } else {
            Settings.send(sender, s.msg("uyar-otomatik-mute-yetkili", "oyuncu", target.name(), "esik", fromWarning.threshold(),
                    "uyari", fromWarning.name(), "sebep", reason.name(), "sure", duration));
        }
        if (start > now) Settings.send(sender, s.msg("sustur-sona-eklendi", "kalan", d.permanent() ? duration : Text.formatDuration(end - now)));
        announceMute(s, sender, target, duration, reason.name());
        if (fromWarning != null && target.online() != null) {
            showScreen(target.online(), s.muteScreen, 0, "sebep", reason.name(), "sure", duration, "yetkili", sender.getName());
        }
        return true;
    }

    /**
     * "engelle" modunda (varsayılan) susturulmuş oyuncuya yeni ceza/uyarı verilmez: bir suça iki ceza olmasın.
     * Bu kontrol veritabanı iş parçacığında yapıldığı için aynı anda gelen iki komuttan ikincisi ilkinin kaydını görür.
     */
    private boolean rejectIfMuted(CommandSender sender, Target target, List<Punishment> history, long now, Settings s) {
        if (s.activeMuteMode != Settings.ActiveMuteMode.ENGELLE) return false;
        Optional<Punishment> active = MuteService.activeMute(history, now);
        if (active.isEmpty()) return false;
        Settings.send(sender, s.msg("zaten-susturulmus", "oyuncu", target.name(), "kalan", ChatGuard.remaining(active.get(), now),
                "yetkili", active.get().staff(), "sebep", active.get().reasonName()));
        return true;
    }

    /** Yeni susturmanın başlangıcı: aktif susturma yoksa şimdi, varsa "uzat" modunda onun bitişi. Engellenirse null. */
    Long startTime(CommandSender sender, Target target, List<Punishment> history, long now, Settings s) {
        Optional<Punishment> active = MuteService.activeMute(history, now);
        if (active.isEmpty()) return now;
        if (s.activeMuteMode == Settings.ActiveMuteMode.ENGELLE || active.get().permanent()) {
            Settings.send(sender, s.msg("zaten-susturulmus", "oyuncu", target.name(), "kalan", ChatGuard.remaining(active.get(), now),
                    "yetkili", active.get().staff(), "sebep", active.get().reasonName()));
            return null;
        }
        return active.get().end();
    }

    void announceMute(Settings s, CommandSender sender, Target target, String duration, String reasonName) {
        Settings.send(target.online(), s.msg("susturuldun", "sebep", reasonName, "sure", duration, "yetkili", sender.getName()));
        notifyStaff(s, s.msg("bildirim-sustur", "yetkili", sender.getName(), "oyuncu", target.name(), "sure", duration, "sebep", reasonName), sender);
        if (s.broadcast) {
            String text = s.msg("duyuru-sustur", "oyuncu", target.name(), "sure", duration, "sebep", reasonName);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.hasPermission(PERM_NOTIFY)) Settings.send(p, text);
            }
        }
    }

    void notifyStaff(Settings s, String text, CommandSender exclude) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p != exclude && p.hasPermission(PERM_NOTIFY)) Settings.send(p, text);
        }
        plugin.getLogger().info(Text.stripColor(text));
    }

    // ===================== Ekran gösterimi =====================

    /**
     * Oyuncunun ekranına başlık + ses gönderir. Folia uyumu için oyuncunun kendi zamanlayıcısında çalışır.
     *
     * @param delayTicks 0 ise hemen (bir sonraki tick), değilse o kadar tick sonra (girişte istemcinin yüklenmesi için)
     */
    void showScreen(Player player, Screen screen, long delayTicks, Object... placeholders) {
        String title = Text.color(Settings.fill(screen.title(), placeholders));
        String subtitle = Text.color(Settings.fill(hasMessage(placeholders) ? screen.subtitle() : screen.subtitleNoMessage(), placeholders));
        boolean sound = screen.sound() != null && !screen.sound().isBlank() && !Text.fold(screen.sound()).equals("yok");
        java.util.function.Consumer<io.papermc.paper.threadedregions.scheduler.ScheduledTask> task = t -> {
            player.sendTitle(title, subtitle, screen.fadeIn(), screen.stay(), screen.fadeOut());
            if (sound) player.playSound(player, screen.sound(), screen.volume(), screen.pitch());
        };
        if (delayTicks > 0) player.getScheduler().runDelayed(plugin, task, null, delayTicks);
        else player.getScheduler().run(plugin, task, null);
    }

    /** Yer tutucularda boş olmayan bir {mesaj} var mı? (yoksa alt başlık "Sebep - " diye boş kalmasın) */
    private static boolean hasMessage(Object... placeholders) {
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            if ("mesaj".equals(placeholders[i])) return !String.valueOf(placeholders[i + 1]).isBlank();
        }
        return true; // mesaj kullanmayan ekranlar (mute ekranı) normal alt başlığı kullanır
    }

    /** Girişte: oyuncu çevrimdışıyken aldığı uyarıları gösterir ve görüldü olarak işaretler. */
    void showUnseenWarnings(Player player, Settings s) {
        List<Punishment> unseen = service().cached(player.getUniqueId()).stream()
                .filter(p -> p.type() == Type.UYARI && !p.seen() && !p.removed()).toList();
        if (unseen.isEmpty()) return;

        SimpleDateFormat dates = new SimpleDateFormat(s.dateFormat);
        Settings.send(player, s.msg("uyari-giriste-baslik", "sayi", unseen.size()));
        for (Punishment p : unseen) {
            Settings.send(player, s.msg("uyari-giriste-satir", "sebep", p.reasonName(), "yetkili", p.staff(),
                    "tarih", dates.format(new Date(p.start())), "mesaj", messageOf(p, s)));
        }
        Punishment latest = unseen.get(unseen.size() - 1);
        showScreen(player, s.warnScreen, 40, "sebep", latest.reasonName(), "yetkili", latest.staff(),
                "mesaj", messageOf(latest, s), "sayi", unseen.size(), "esik", "-");
        service().run(() -> {
            for (Punishment p : unseen) service().markSeen(p);
            return null;
        });
    }

    /** Uyarı kaydının açıklaması: /uyar ise kendi sebebinin, /sustur adımı ise bağlı uyarı sebebinin mesajı. */
    private static String messageOf(Punishment warning, Settings s) {
        WarnReason w = warning.isWarnCommand() ? s.warnReasons.get(warning.reasonKey()) : s.warnLinkedTo(warning.reasonKey());
        return w == null ? "" : w.message();
    }
}
