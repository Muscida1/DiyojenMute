package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.command.AdminCommand;
import tr.com.diyojennw.mute.command.BaseCommand;
import tr.com.diyojennw.mute.command.MuteCommands;
import tr.com.diyojennw.mute.command.WarnCommands;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.listener.ChatGuard;
import tr.com.diyojennw.mute.model.Punishment;
import tr.com.diyojennw.mute.service.ActionLock;
import tr.com.diyojennw.mute.service.PenaltyCalculator;
import tr.com.diyojennw.mute.service.Punisher;
import tr.com.diyojennw.mute.storage.MuteService;
import tr.com.diyojennw.mute.storage.Storage;
import tr.com.diyojennw.mute.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

/**
 * DiyojenMute — sebep/kategori tabanlı, tekrarlandıkça artan ve zamanla unutulan susturma + uyarı sistemi.
 *
 * Dosya düzeni (yukarıdan aşağıya bir komutun izlediği yol):
 *   DiyojenMute       → açılış/kapanış, komut ve olay kaydı (bu dosya)
 *   BaseCommand       → komutların ortak tabanı: izin kontrolü, tab tamamlama, arka planda çalıştırma
 *   MuteCommands      → /sustur /msustur /susturkaldir /cezagecmisi
 *   WarnCommands      → /uyar /uyarikaldir
 *   ActionLock        → işlem kilidi: bir oyuncuya 30 sn içinde ikinci uyarı/mute uygulanamaz
 *   AdminCommand      → /cezasistemi: oyun içinden kategori, sebep ve uyarı yönetimi
 *   ChatGuard         → sohbet/komut engelleme, girişte bekleyen uyarılar, önbellek yükleme
 *   Punisher          → ceza ve uyarı akışları, otomatik mute, ekran (başlık + ses), bildirimler
 *   PenaltyCalculator → süre hesabı (tekrar, kategori, unutma) ve uyarı sayımı — saf mantık
 *   Settings          → config.yml + sebepler.yml + uyarilar.yml okuma, mesajlar
 *   MuteService       → tek veritabanı iş parçacığı + çevrimiçi oyuncu önbelleği
 *   Storage           → SQLite / MySQL
 *   Punishment, Text  → kayıt modeli; süre/renk/Türkçe karakter yardımcıları
 */
public final class DiyojenMute extends JavaPlugin {

    private volatile Settings settings;
    private MuteService service;
    private final Punisher punisher = new Punisher(this);
    private final ActionLock actionLock = new ActionLock();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!reasonsFile().exists()) saveResource("sebepler.yml", false);
        if (!warnsFile().exists()) saveResource("uyarilar.yml", false);
        reloadSettings();

        try {
            Storage storage = createStorage(getConfig());
            storage.open();
            service = new MuteService(storage, getLogger());
        } catch (Exception e) {
            getLogger().severe("Veritabanına bağlanılamadı, eklenti kapatılıyor: " + e.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        register(new MuteCommands(this), "sustur", "msustur", "susturkaldir", "cezagecmisi");
        register(new WarnCommands(this), "uyar", "uyarikaldir");
        register(new AdminCommand(this), "cezasistemi");
        Bukkit.getPluginManager().registerEvents(new ChatGuard(this), this);
        for (Player online : Bukkit.getOnlinePlayers()) service.loadOnlineAsync(online.getUniqueId());
        getLogger().info("Hazır: " + settings.categories.size() + " kategori, " + settings.reasonCount() + " sebep, "
                + settings.warnReasons.size() + " uyarı sebebi.");
    }

    private void register(BaseCommand executor, String... names) {
        for (String name : names) {
            PluginCommand command = getCommand(name);
            if (command == null) continue;
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
    }

    @Override
    public void onDisable() {
        if (service != null) service.shutdown();
    }

    /** config.yml, sebepler.yml ve uyarilar.yml'yi yeniden okur. Hatasız yüklendiyse true. */
    public boolean reloadSettings() {
        reloadConfig();
        Settings fresh = Settings.load(getConfig(), YamlConfiguration.loadConfiguration(reasonsFile()),
                YamlConfiguration.loadConfiguration(warnsFile()), getLogger());
        settings = fresh;
        return !fresh.hadErrors;
    }

    private Storage createStorage(FileConfiguration c) throws ClassNotFoundException {
        if (Text.fold(c.getString("veritabani.tur", "sqlite")).equals("mysql")) {
            Class.forName("com.mysql.cj.jdbc.Driver");
            String url = "jdbc:mysql://" + c.getString("veritabani.mysql.adres", "localhost") + ":" + c.getLong("veritabani.mysql.port", 3306)
                    + "/" + c.getString("veritabani.mysql.veritabani", "minecraft") + "?" + c.getString("veritabani.mysql.ek-ayarlar", "");
            return new Storage(url, c.getString("veritabani.mysql.kullanici", "root"), c.getString("veritabani.mysql.sifre", ""), true);
        }
        Class.forName("org.sqlite.JDBC");
        File db = new File(getDataFolder(), c.getString("veritabani.sqlite-dosya", "cezalar.db"));
        return new Storage("jdbc:sqlite:" + db.getAbsolutePath(), null, null, false);
    }

    public File reasonsFile() {
        return new File(getDataFolder(), "sebepler.yml");
    }

    public File warnsFile() {
        return new File(getDataFolder(), "uyarilar.yml");
    }

    public ActionLock actionLock() {
        return actionLock;
    }

    public Punisher punisher() {
        return punisher;
    }

    public Settings settings() {
        return settings;
    }

    public MuteService service() {
        return service;
    }
}
