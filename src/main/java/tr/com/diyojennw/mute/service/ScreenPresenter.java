package tr.com.diyojennw.mute.service;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Screen;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.util.Text;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.function.Consumer;

/** Başlık ile ses aynı oyuncunun EntityScheduler görevinde kalır. */
final class ScreenPresenter {
    private static final long MILLIS_PER_TICK = 50;

    private final DiyojenMute plugin;

    ScreenPresenter(DiyojenMute plugin) {
        this.plugin = plugin;
    }

    void showWarning(Player player, Screen screen, long delayTicks, Object reason, String staff, Component message,
                     int count, String threshold) {
        show(player, screen, delayTicks, "sebep", reason, "yetkili", staff, "mesaj", message, "sayi", count, "esik", threshold);
    }

    void show(Player player, Screen screen, long delayTicks, Object... placeholders) {
        Settings s = plugin.settings();
        Title title = Title.title(
                s.render(screen.title(), placeholders),
                s.render(hasMessage(placeholders) ? screen.subtitle() : screen.subtitleNoMessage(), placeholders),
                Title.Times.times(ticks(screen.fadeIn()), ticks(screen.stay()), ticks(screen.fadeOut())));
        boolean sound = screen.sound() != null && !screen.sound().isBlank() && !Text.fold(screen.sound()).equals("yok");
        Consumer<ScheduledTask> task = t -> {
            player.showTitle(title);
            if (sound) player.playSound(player, screen.sound(), screen.volume(), screen.pitch());
        };
        if (delayTicks > 0) player.getScheduler().runDelayed(plugin, task, null, delayTicks);
        else player.getScheduler().run(plugin, task, null);
    }

    private static Duration ticks(int ticks) {
        return Duration.ofMillis(ticks * MILLIS_PER_TICK);
    }

    private static boolean hasMessage(Object... placeholders) {
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            if ("mesaj".equals(placeholders[i])) {
                Object message = placeholders[i + 1];
                return !(message instanceof Component component ? Messages.plain(component) : String.valueOf(message)).isBlank();
            }
        }
        return true; // mesaj kullanmayan ekranlar (mute ekranı) normal alt başlığı kullanır
    }
}
