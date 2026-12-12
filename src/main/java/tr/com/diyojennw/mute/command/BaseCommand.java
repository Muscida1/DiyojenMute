package tr.com.diyojennw.mute.command;

import tr.com.diyojennw.mute.DiyojenMute;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;

/**
 * Tüm komut sınıflarının ortak tabanı: izin kontrolü, tab tamamlama filtresi ve veritabanı iş parçacığında çalıştırma.
 * Alt sınıflar yalnızca {@link #permission}, {@link #execute} ve {@link #suggestions} yazar.
 */
public abstract class BaseCommand implements CommandExecutor, TabCompleter {

    protected final DiyojenMute plugin;

    public BaseCommand(DiyojenMute plugin) {
        this.plugin = plugin;
    }

    /** Bu komut adı için gereken izin. */
    protected abstract String permission(String command);

    /** İzin kontrolünden sonra çalışır. */
    protected abstract void execute(CommandSender sender, String command, String[] args, Settings s);

    /** Son argüman için öneriler (filtreleme taban sınıfta yapılır). */
    protected abstract List<String> suggestions(CommandSender sender, String command, String[] args, Settings s);

    @Override
    public final boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Settings s = plugin.settings();
        if (!sender.hasPermission(permission(command.getName()))) {
            Settings.send(sender, s.msg("yetki-yok"));
            return true;
        }
        execute(sender, command.getName(), args, s);
        return true;
    }

    @Override
    public final List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(permission(command.getName()))) return List.of();
        String typed = Text.fold(args.length == 0 ? "" : args[args.length - 1]);
        Settings s = plugin.settings();
        String name = command.getName();
        return suggestions(sender, name, args, s).stream()
                .filter(option -> Text.fold(option).startsWith(typed) || matchesDisplayName(name, args, s, option, typed)).toList();
    }

    protected boolean matchesDisplayName(String command, String[] args, Settings s, String key, String prefix) {
        return false;
    }

    // ===================== Ortak yardımcılar =====================

    @FunctionalInterface
    public interface DatabaseJob { void run() throws Exception; }

    /** İşi veritabanı iş parçacığında çalıştırır; hata olursa yetkiliye bildirir (ayrıntı konsola yazılır). */
    protected void async(CommandSender sender, Settings s, DatabaseJob job) {
        plugin.service().run(() -> { job.run(); return null; })
                .exceptionally(e -> { Settings.send(sender, s.msg("veritabani-hatasi")); return null; });
    }

    /** args[from..] → "kelime kelime" */
    public static String join(String[] args, int from) {
        return args.length > from ? String.join(" ", Arrays.copyOfRange(args, from, args.length)) : "";
    }

    public static List<String> playerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }
}
