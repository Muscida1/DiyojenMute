package com.diyojen.mute;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.*;

import java.util.Locale;
import java.util.Optional;

/** Susturulmuş oyuncunun sohbetini ve özel mesaj komutlarını engeller; girişte bekleyen uyarıları gösterir, önbelleği yönetir. */
@SuppressWarnings("deprecation") // AsyncPlayerChatEvent: eski sohbet eklentilerinden önce engelleyebilmek için dinleniyor
final class ChatGuard implements Listener {

    private final DiyojenMute plugin;

    ChatGuard(DiyojenMute plugin) {
        this.plugin = plugin;
    }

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
        if (s.notifyOnJoin) {
            plugin.service().activeMute(player.getUniqueId(), now).ifPresent(mute ->
                    Settings.send(player, s.msg("susturulmussun", "kalan", remaining(mute, now), "sebep", mute.reasonName())));
        }
        plugin.punisher().showUnseenWarnings(player, s); // çevrimdışıyken alınan uyarılar
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        plugin.service().unloadOnline(event.getPlayer().getUniqueId());
    }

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
        if (plugin.settings().blockedCommands.contains(label)) {
            blockIfMuted(event.getPlayer(), event, "komut-engellendi");
        }
    }

    private void blockIfMuted(Player player, Cancellable event, String messageKey) {
        long now = System.currentTimeMillis();
        Optional<Punishment> mute = plugin.service().activeMute(player.getUniqueId(), now);
        if (mute.isEmpty()) return;
        event.setCancelled(true);
        Settings.send(player, plugin.settings().msg(messageKey, "kalan", remaining(mute.get(), now), "sebep", mute.get().reasonName()));
    }

    static String remaining(Punishment mute, long now) {
        return mute.permanent() ? Text.formatDuration(Text.PERMANENT) : Text.formatDuration(mute.end() - now);
    }
}
