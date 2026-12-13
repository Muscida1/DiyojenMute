package tr.com.diyojennw.mute.listener;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.model.Punishment;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Susturulmuş oyuncunun sohbetini ve özel mesaj komutlarını engeller; girişte bekleyen uyarıları gösterir, önbelleği yönetir. */
@SuppressWarnings("deprecation") // AsyncPlayerChatEvent: eski sohbet eklentilerinden önce engelleyebilmek için dinleniyor
public final class ChatGuard implements Listener {

    private record Notice(long muteId, long sentAt) {}

    private final DiyojenMute plugin;
    private final ConcurrentHashMap<UUID, Notice> lastNotices = new ConcurrentHashMap<>();

    public ChatGuard(DiyojenMute plugin) {
        this.plugin = plugin;
    }

    /*
     * NOT - EventPriority.MONITOR hakkında:
     * MONITOR normalde yalnızca "sonucu izlemek" içindir; bu öncelikte olayı değiştirmemek gerekir.
     * Burada olayı değiştirmiyoruz, yalnızca okuyoruz: giriş başka bir eklenti (ban, beyaz liste vb.)
     * tarafından reddedildiyse ceza kayıtlarını boşuna yüklememek için sonucun KESİNLEŞMİŞ hâlini görmemiz gerekiyor.
     * Bu eklenti sunucumuza özel olduğu ve hiçbir eklentinin bizden sonra karar vermesi gerekmediği için
     * MONITOR kullanmakta sakınca yok. Aynı gerekçe aşağıdaki onQuit (önbellek temizliği) için de geçerli.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            plugin.service().loadOnline(event.getUniqueId());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Settings s = plugin.settings();
        Player player = event.getPlayer();
        long now = System.currentTimeMillis();
        if (s.notifyOnJoin()) {
            plugin.service().activeMute(player.getUniqueId(), now).ifPresent(mute ->
                    sendMutedMessage(player, s, "susturulmussun", mute, now));
        }
        plugin.punisher().showUnseenWarnings(player, s); // çevrimdışıyken alınan uyarılar
    }

    // MONITOR: diğer eklentiler çıkış olayıyla işini bitirdikten sonra önbellekten sileriz (yukarıdaki nota bakın)
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        plugin.service().unloadOnline(playerId);
        lastNotices.remove(playerId);
    }

    // Sohbet/komut engelleme LOWEST'tedir: susturulmuş oyuncunun mesajı, diğer eklentiler (Discord köprüsü,
    // sohbet biçimlendirici vb.) görmeden iptal edilir.
    // Paper'ın yeni sohbet olayı
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        blockIfMuted(event.getPlayer(), event, "susturulmussun");
    }

    // Eski sohbet olayı (EssentialsChat, LPC vb. bunu kullanır; onlardan önce engellemek için)
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLegacyChat(AsyncPlayerChatEvent event) {
        blockIfMuted(event.getPlayer(), event, "susturulmussun");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String label = event.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        label = label.substring(label.indexOf(':') + 1); // "essentials:msg" → "msg"
        if (plugin.settings().blockedCommands().contains(label)) {
            blockIfMuted(event.getPlayer(), event, "komut-engellendi");
        }
    }

    private void blockIfMuted(Player player, Cancellable event, String messageKey) {
        long now = System.currentTimeMillis();
        Punishment mute = plugin.service().activeMute(player.getUniqueId(), now).orElse(null);
        if (mute == null) return;
        // Bekleme süresi yalnızca bildirimi bastırır.
        event.setCancelled(true);
        Settings s = plugin.settings();
        if (s.mutedMessageCooldown() > 0) {
            Notice notice = new Notice(mute.id(), System.nanoTime());
            long cooldown = TimeUnit.MILLISECONDS.toNanos(s.mutedMessageCooldown());
            Notice selected = lastNotices.compute(player.getUniqueId(), (id, previous) ->
                    previous != null && previous.muteId() == notice.muteId() && notice.sentAt() - previous.sentAt() < cooldown
                            ? previous : notice);
            if (selected != notice) return;
        }
        sendMutedMessage(player, s, messageKey, mute, now);
    }

    private void sendMutedMessage(Player player, Settings s, String key, Punishment mute, long now) {
        Messages.send(player, s.msg(key, "kalan", mute.remainingText(now), "sebep", s.punishmentReason(mute), "yetkili", mute.staff()));
    }
}
