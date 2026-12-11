package org.bukkit;
import java.util.*;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
/** TEST SÜRÜMÜ: çevrimiçi oyuncular ve önbellek testten doldurulur. */
public final class Bukkit {
  public static final List<Player> ONLINE = new ArrayList<>();
  public static final Map<String, OfflinePlayer> OFFLINE_CACHE = new HashMap<>();
  public static final TestPluginManager PLUGIN_MANAGER = new TestPluginManager();
  public static void reset() { ONLINE.clear(); OFFLINE_CACHE.clear(); PLUGIN_MANAGER.listeners.clear(); PLUGIN_MANAGER.disabled = false; }
  public static Collection<? extends Player> getOnlinePlayers() { return List.copyOf(ONLINE); }
  public static Player getPlayerExact(String name) { for (Player p : ONLINE) if (p.getName().equalsIgnoreCase(name)) return p; return null; }
  public static OfflinePlayer getOfflinePlayerIfCached(String name) { return OFFLINE_CACHE.get(name.toLowerCase(Locale.ROOT)); }
  public static PluginManager getPluginManager() { return PLUGIN_MANAGER; }
  public static final class TestPluginManager implements PluginManager {
    public final List<Listener> listeners = new ArrayList<>();
    public boolean disabled;
    public void registerEvents(Listener l, Plugin p) { listeners.add(l); }
    public void disablePlugin(Plugin p) { disabled = true; }
  }
}
