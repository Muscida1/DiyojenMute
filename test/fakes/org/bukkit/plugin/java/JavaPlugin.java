package org.bukkit.plugin.java;
import java.io.File;
import java.util.*;
import java.util.logging.Logger;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
/** TEST SÜRÜMÜ: veri klasörü testten verilir, ayarlar YamlConfiguration.FILES kaydından okunur. */
public abstract class JavaPlugin implements org.bukkit.plugin.Plugin {
  public static File nextDataFolder;
  private final File dataFolder = nextDataFolder;
  private final Map<String, PluginCommand> commands = new HashMap<>();
  /** Eklentinin konsola yazdığı her satır (test doğrulaması için). */
  public static final List<String> LOG = Collections.synchronizedList(new ArrayList<>());
  private final Logger logger = Logger.getLogger("DiyojenMute-test-" + System.nanoTime());
  { logger.setUseParentHandlers(false);
    logger.addHandler(new java.util.logging.Handler() {
      public void publish(java.util.logging.LogRecord r) { LOG.add(r.getLevel() + ": " + r.getMessage()); }
      public void flush() {} public void close() {} }); }
  private FileConfiguration config;
  public void onEnable() {} public void onDisable() {}
  public final File getDataFolder() { return dataFolder; }
  public FileConfiguration getConfig() { if (config == null) reloadConfig(); return config; }
  public void reloadConfig() { config = YamlConfiguration.loadConfiguration(new File(dataFolder, "config.yml")); }
  public void saveDefaultConfig() { saveResource("config.yml", false); }
  public void saveConfig() {}
  public void saveResource(String name, boolean replace) {
    String key = new File(dataFolder, name).getAbsolutePath();
    if (replace || !YamlConfiguration.FILES.containsKey(key)) YamlConfiguration.FILES.put(key, YamlConfiguration.deepCopy(YamlConfiguration.RESOURCES.get(name)));
  }
  public PluginCommand getCommand(String name) { return commands.computeIfAbsent(name, PluginCommand::new); }
  public Logger getLogger() { return logger; }
}
