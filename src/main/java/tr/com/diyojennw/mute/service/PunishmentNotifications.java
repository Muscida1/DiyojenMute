package tr.com.diyojennw.mute.service;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.service.Punisher.Target;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

final class PunishmentNotifications {
    private static final String PERM_NOTIFY = "diyojenmute.bildirim";

    private final DiyojenMute plugin;

    PunishmentNotifications(DiyojenMute plugin) {
        this.plugin = plugin;
    }

    void announceMute(Settings s, CommandSender sender, Target target, String duration, Object reasonName) {
        Object[] details = {"oyuncu", target.name(), "sure", duration, "sebep", reasonName, "yetkili", sender.getName()};
        Messages.send(target.online(), s.msg("susturuldun", "sebep", reasonName, "sure", duration, "yetkili", sender.getName()));
        notifyStaff(s.msg("bildirim-sustur", details), sender);
        if (s.broadcast()) {
            Component text = s.msg("duyuru-sustur", details);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.getUniqueId().equals(target.uuid()) && !p.hasPermission(PERM_NOTIFY)) {
                    Messages.send(p, text);
                }
            }
        }
    }

    void notifyStaff(Component text, CommandSender exclude) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p != exclude && p.hasPermission(PERM_NOTIFY)) Messages.send(p, text);
        }
        plugin.getLogger().info(Messages.plain(text));
    }
}
