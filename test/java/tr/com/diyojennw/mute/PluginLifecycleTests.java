package tr.com.diyojennw.mute;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

import static tr.com.diyojennw.mute.PluginTests.*;
import static tr.com.diyojennw.mute.TestKit.*;

/** Eklentinin açılışı ve ayarların yeniden yüklenmesi. */
final class PluginLifecycleTests {

    private PluginLifecycleTests() {}

    static void startupTests() throws Exception {
        group("7. Eklentinin açılması");
        test("7 komut ve sohbet dinleyicisi kaydedilir", () -> {
            start();
            for (String c : List.of("sustur", "msustur", "susturkaldir", "cezagecmisi", "uyar", "uyarikaldir", "cezasistemi")) {
                yes(plugin.getCommand(c).executor != null && plugin.getCommand(c).completer != null, c + " kaydedilmedi");
            }
            eq(Bukkit.PLUGIN_MANAGER.listeners.size(), 1);
            yes(!Bukkit.PLUGIN_MANAGER.disabled, "eklenti kapandı");
        });
        test("Varsayılan sebepler.yml veri klasörüne çıkarılır", () -> {
            start();
            yes(reasonsFileData() != null && reasonsFileData().containsKey("kategoriler"), "sebepler.yml oluşmadı");
        });
        test("Açılışta konsola özet yazılır (4 kategori, 13 sebep, 9 uyarı sebebi)", () -> {
            start();
            yes(JavaPlugin.LOG.stream().anyMatch(l -> l.contains("4 kategori, 13 sebep, 9 uyarı sebebi")), "log: " + JavaPlugin.LOG);
        });
        test("Veritabanı açılamazsa eklenti kendini güvenle kapatır", () -> {
            start(c -> put(c, "veritabani.tur", "mysql"), null); // test ortamında MySQL sürücüsü yok
            yes(Bukkit.PLUGIN_MANAGER.disabled, "eklenti kapanmadı");
            yes(JavaPlugin.LOG.stream().anyMatch(l -> l.contains("Veritabanına bağlanılamadı")), "hata yazılmadı");
        });
        test("Sunucu açıkken yüklenirse içerideki oyuncuların cezası da uygulanır", () -> {
            start();
            TestPlayer veli = oyuncu("Veli");
            join(veli);
            cmd(new Console(), "sustur", "Veli", "hakaret");
            plugin.onDisable();
            TestPlayer stillOnline = veli;
            Bukkit.PLUGIN_MANAGER.listeners.clear();
            JavaPlugin.nextDataFolder = plugin.getDataFolder();
            plugin = new DiyojenMute();
            plugin.onEnable();
            flush();
            yes(!chat(stillOnline), "yeniden yüklemeden sonra konuşabildi");
        });
    }
}
