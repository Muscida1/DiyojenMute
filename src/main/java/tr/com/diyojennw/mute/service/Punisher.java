package tr.com.diyojennw.mute.service;

import tr.com.diyojennw.mute.service.PenaltyCalculator.Decision;
import tr.com.diyojennw.mute.model.Punishment.Type;
import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Screen;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.listener.ChatGuard;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.model.Reason;
import tr.com.diyojennw.mute.model.WarnReason;
import tr.com.diyojennw.mute.storage.MuteService;
import tr.com.diyojennw.mute.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import java.sql.SQLException;
import java.time.Duration;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Ceza ve uyarı akışlarının tek yeri: /sustur, /uyar, otomatik mute, ekran gösterimi ve bildirimler.
 * "DB iş parçacığında" yazan metotlar yalnızca MuteService.run(...) içinden çağrılır.
 */
public final class Punisher {

    static final String PERM_NOTIFY = "diyojenmute.bildirim";
    static final String PERM_EXEMPT = "diyojenmute.muaf";

    /** Komutun hedef aldığı oyuncu. online/offline: çevrimiçiyse Player, değilse sunucunun önbelleğindeki kayıt. */
    public record Target(UUID uuid, String name, Player online, OfflinePlayer offline) {}

    private final DiyojenMute plugin;

    public Punisher(DiyojenMute plugin) {
        this.plugin = plugin;
    }

    private MuteService service() {
        return plugin.service();
    }

    // ===================== Hedef bulma =====================

    public Target resolve(CommandSender sender, String name, Settings s) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return new Target(online.getUniqueId(), online.getName(), online, online);
        OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(name);
        if (offline != null && offline.getName() != null) return new Target(offline.getUniqueId(), offline.getName(), null, offline);
        Settings.send(sender, s.msg("oyuncu-bulunamadi", "girdi", name));
        return null;
    }

    /** Muaf (diyojenmute.muaf) oyuncular susturulamaz/uyarılamaz. Yalnızca çevrimiçiyken kontrol edilebilir. */
    public static boolean isExempt(CommandSender sender, Target target, Settings s) {
        if (target.online() == null || !target.online().hasPermission(PERM_EXEMPT)) return false;
        Settings.send(sender, s.msg("muaf", "oyuncu", target.name()));
        return true;
    }

    // ===================== /sustur (DB iş parçacığında) =====================

    /** @return bir şey uygulandıysa (mute veya uyarı) true; reddedildiyse false */
    public boolean reasonMute(CommandSender sender, Target target, Reason reason, String note, Settings s) throws SQLException {
        long now = System.currentTimeMillis();
        List<Punishment> history = service().history(target.uuid());
        if (rejectIfMuted(sender, target, history, now, s)) return false;
        boolean newPlayer = !reason.warnFirst() && isProtectedNewPlayer(target, reason, s);
        Decision d = PenaltyCalculator.decide(history, reason, s, now, reason.warnFirst() || newPlayer);

        if (!d.warnOnly()) return applyMute(sender, target, reason, d, note, history, now, s, null);
        // Önce uyarı adımı ("once-uyari" sebepleri veya yeni oyuncu koruması)
        Component reasonName = s.configText(reason.name());
        service().save(new Punishment(0, target.uuid(), target.name(), Type.UYARI, reason.key(), reason.categoryKey(),
                Messages.plain(reasonName), sender.getName(), note, now, now, null, 0, target.online() != null));
        Settings.send(sender, s.msg("uyari-yetkili", "oyuncu", target.name(), "sebep", reasonName, "sure", Text.formatDuration(d.duration())));
        if (newPlayer) Settings.send(sender, s.msg("yeni-oyuncu-uyari", "sure", Text.formatDuration(s.newPlayerPlaytime)));
        if (target.online() == null) Settings.send(sender, s.msg("uyar-cevrimdisi"));
        notifyStaff(s, s.msg("bildirim-uyari", "yetkili", sender.getName(), "oyuncu", target.name(), "sebep", reasonName), sender);
        if (target.online() != null) {
            WarnReason linked = s.warnLinkedTo(reason.key()); // varsa aynı konudaki uyarının açıklaması gösterilir
            Component message = linked == null ? Component.empty() : s.configText(linked.message());
            Settings.send(target.online(), s.msg("uyarildin", "sebep", reasonName, "yetkili", sender.getName()));
            if (!Messages.plain(message).isBlank()) Settings.send(target.online(), s.msg("uyari-aciklama", "mesaj", message));
            showScreen(target.online(), s.warnScreen, 0, "sebep", reasonName, "yetkili", sender.getName(), "mesaj", message, "sayi", 1, "esik", "-");
        }
        return true;
    }

    /** Yeni oyuncu koruması: oynama süresi sınırın altındaysa ilk ceza uyarıya döner. */
    public boolean isProtectedNewPlayer(Target target, Reason reason, Settings s) {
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
    public boolean warn(CommandSender sender, Target target, WarnReason w, String note, Settings s) throws SQLException {
        long now = System.currentTimeMillis();
        List<Punishment> history = service().history(target.uuid());
        if (rejectIfMuted(sender, target, history, now, s)) return false;
        int count = PenaltyCalculator.activeWarnings(history, w, s, now).size() + 1;
        boolean online = target.online() != null;
        String threshold = w.mutes() ? String.valueOf(w.threshold()) : "-";
        Component reasonName = s.configText(w.name());

        service().save(new Punishment(0, target.uuid(), target.name(), Type.UYARI, w.key(), Punishment.WARN_CATEGORY,
                Messages.plain(reasonName), sender.getName(), note, now, now, null, 0, online));
        notifyStaff(s, s.msg("bildirim-uyar", "yetkili", sender.getName(), "oyuncu", target.name(), "sebep", reasonName, "sayi", count, "esik", threshold), sender);

        Reason mute = w.mutes() ? s.findReasonByKey(w.muteReasonKey()) : null;
        if (mute != null && count >= w.threshold()) {
            // Sınır doldu → bağlı mute sebebi uygulanır (süre mute sisteminin tekrar kurallarıyla hesaplanır)
            Decision d = PenaltyCalculator.decide(history, mute, s, now, false);
            String autoNote = Messages.plain(s.msg("otomatik-mute-notu", "esik", w.threshold(), "sebep", reasonName));
            if (online) Settings.send(target.online(), s.msg("uyari-sinir-doldu", "esik", w.threshold(), "sebep", reasonName));
            applyMute(sender, target, mute, d, autoNote, history, now, s, w);
            return true; // uyarı kaydedildi (mute "engelle" modunda reddedilmiş olsa bile)
        }

        Component next = Component.empty();
        if (mute != null) {
            int left = w.threshold() - count;
            next = left == 1
                    ? s.msg("uyari-sonraki-mute", "sure", Text.formatDuration(PenaltyCalculator.decide(history, mute, s, now, false).duration()))
                    : s.msg("uyari-kalan", "kalan", left);
        }
        Settings.send(sender, s.msg("uyar-yetkili", "oyuncu", target.name(), "sebep", reasonName, "sayi", count, "esik", threshold));
        if (!online) {
            Settings.send(sender, s.msg("uyar-cevrimdisi"));
            return true;
        }
        Component message = s.configText(w.message());
        Settings.send(target.online(), s.msg("uyarildin-detay", "yetkili", sender.getName(), "sebep", reasonName, "mesaj", message,
                "sayi", count, "esik", threshold, "sonraki", next));
        showScreen(target.online(), s.warnScreen, 0, "sebep", reasonName, "yetkili", sender.getName(), "mesaj", message, "sayi", count, "esik", threshold);
        return true;
    }

    // ===================== /msustur (DB iş parçacığında) =====================

    /** @return susturma uygulandıysa true */
    public boolean manualMute(CommandSender sender, Target target, long duration, String reasonText, Settings s) throws SQLException {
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
    public boolean applyMute(CommandSender sender, Target target, Reason reason, Decision d, String note,
                      List<Punishment> history, long now, Settings s, WarnReason fromWarning) throws SQLException {
        Long start = startTime(sender, target, history, now, s);
        if (start == null) return false;
        long end = d.permanent() ? Text.PERMANENT : start + d.duration();
        Component reasonName = s.configText(reason.name());
        service().save(new Punishment(0, target.uuid(), target.name(), Type.SEBEPLI, reason.key(), reason.categoryKey(),
                Messages.plain(reasonName), sender.getName(), note, start, end, null, 0, true));

        String duration = Text.formatDuration(d.duration());
        if (fromWarning == null) {
            Settings.send(sender, s.msg("sustur-yetkili", "oyuncu", target.name(), "sure", duration, "sebep", reasonName,
                    "temel", Text.formatDuration(d.baseDuration()), "ayni", d.sameCount(), "farkli", d.otherCount()));
        } else {
            Settings.send(sender, s.msg("uyar-otomatik-mute-yetkili", "oyuncu", target.name(), "esik", fromWarning.threshold(),
                    "uyari", s.configText(fromWarning.name()), "sebep", reasonName, "sure", duration));
        }
        if (start > now) Settings.send(sender, s.msg("sustur-sona-eklendi", "kalan", d.permanent() ? duration : Text.formatDuration(end - now)));
        announceMute(s, sender, target, duration, reasonName);
        if (fromWarning != null && target.online() != null) {
            showScreen(target.online(), s.muteScreen, 0, "sebep", reasonName, "sure", duration, "yetkili", sender.getName());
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
                "yetkili", active.get().staff(), "sebep", s.punishmentReason(active.get())));
        return true;
    }

    /** Yeni susturmanın başlangıcı: aktif susturma yoksa şimdi, varsa "uzat" modunda onun bitişi. Engellenirse null. */
    public Long startTime(CommandSender sender, Target target, List<Punishment> history, long now, Settings s) {
        Optional<Punishment> active = MuteService.activeMute(history, now);
        if (active.isEmpty()) return now;
        if (s.activeMuteMode == Settings.ActiveMuteMode.ENGELLE || active.get().permanent()) {
            Settings.send(sender, s.msg("zaten-susturulmus", "oyuncu", target.name(), "kalan", ChatGuard.remaining(active.get(), now),
                    "yetkili", active.get().staff(), "sebep", s.punishmentReason(active.get())));
            return null;
        }
        return active.get().end();
    }

    private void announceMute(Settings s, CommandSender sender, Target target, String duration, Object reasonName) {
        Settings.send(target.online(), s.msg("susturuldun", "sebep", reasonName, "sure", duration, "yetkili", sender.getName()));
        notifyStaff(s, s.msg("bildirim-sustur", "yetkili", sender.getName(), "oyuncu", target.name(), "sure", duration, "sebep", reasonName), sender);
        if (s.broadcast) {
            Component text = s.msg("duyuru-sustur", "oyuncu", target.name(), "sure", duration,
                    "sebep", reasonName, "yetkili", sender.getName());
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.getUniqueId().equals(target.uuid()) && !p.hasPermission(PERM_NOTIFY)) {
                    Settings.send(p, text);
                }
            }
        }
    }

    public void notifyStaff(Settings s, Component text, CommandSender exclude) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p != exclude && p.hasPermission(PERM_NOTIFY)) Settings.send(p, text);
        }
        plugin.getLogger().info(Messages.plain(text));
    }

    // ===================== Ekran gösterimi =====================

    /**
     * Oyuncunun ekranına başlık + ses gönderir. Folia uyumu için oyuncunun kendi zamanlayıcısında çalışır.
     *
     * @param delayTicks 0 ise hemen (bir sonraki tick), değilse o kadar tick sonra (girişte istemcinin yüklenmesi için)
     */
    public void showScreen(Player player, Screen screen, long delayTicks, Object... placeholders) {
        Settings s = plugin.settings();
        Title title = Title.title(
                s.render(screen.title(), placeholders),
                s.render(hasMessage(placeholders) ? screen.subtitle() : screen.subtitleNoMessage(), placeholders),
                Title.Times.times(ticks(screen.fadeIn()), ticks(screen.stay()), ticks(screen.fadeOut())));
        boolean sound = screen.sound() != null && !screen.sound().isBlank() && !Text.fold(screen.sound()).equals("yok");
        java.util.function.Consumer<io.papermc.paper.threadedregions.scheduler.ScheduledTask> task = t -> {
            player.showTitle(title);
            if (sound) player.playSound(player, screen.sound(), screen.volume(), screen.pitch());
        };
        if (delayTicks > 0) player.getScheduler().runDelayed(plugin, task, null, delayTicks);
        else player.getScheduler().run(plugin, task, null);
    }

    private static Duration ticks(int ticks) {
        return Duration.ofMillis(ticks * 50L);
    }

    /** Yer tutucularda boş olmayan bir <mesaj> var mı? (yoksa alt başlık "Sebep - " diye boş kalmasın) */
    private static boolean hasMessage(Object... placeholders) {
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            if ("mesaj".equals(placeholders[i])) {
                Object message = placeholders[i + 1];
                return !(message instanceof Component component ? Messages.plain(component) : String.valueOf(message)).isBlank();
            }
        }
        return true; // mesaj kullanmayan ekranlar (mute ekranı) normal alt başlığı kullanır
    }

    /** Girişte: oyuncu çevrimdışıyken aldığı uyarıları gösterir ve görüldü olarak işaretler. */
    public void showUnseenWarnings(Player player, Settings s) {
        List<Punishment> unseen = service().cached(player.getUniqueId()).stream()
                .filter(p -> p.type() == Type.UYARI && !p.seen() && !p.removed()).toList();
        if (unseen.isEmpty()) return;

        SimpleDateFormat dates = new SimpleDateFormat(s.dateFormat);
        Settings.send(player, s.msg("uyari-giriste-baslik", "sayi", unseen.size()));
        for (Punishment p : unseen) {
            Settings.send(player, s.msg("uyari-giriste-satir", "sebep", s.punishmentReason(p), "yetkili", p.staff(),
                    "tarih", dates.format(new Date(p.start())), "mesaj", messageOf(p, s)));
        }
        Punishment latest = unseen.get(unseen.size() - 1);
        showScreen(player, s.warnScreen, 40, "sebep", s.punishmentReason(latest), "yetkili", latest.staff(),
                "mesaj", messageOf(latest, s), "sayi", unseen.size(), "esik", "-");
        service().run(() -> {
            for (Punishment p : unseen) service().markSeen(p);
            return null;
        });
    }

    /** Uyarı kaydının açıklaması: /uyar ise kendi sebebinin, /sustur adımı ise bağlı uyarı sebebinin mesajı. */
    private static Component messageOf(Punishment warning, Settings s) {
        WarnReason w = warning.isWarnCommand() ? s.warnReasons.get(warning.reasonKey()) : s.warnLinkedTo(warning.reasonKey());
        return w == null ? Component.empty() : s.configText(w.message());
    }
}
