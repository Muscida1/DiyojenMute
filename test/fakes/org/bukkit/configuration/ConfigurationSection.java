package org.bukkit.configuration;
import java.util.*;
public interface ConfigurationSection {
  Set<String> getKeys(boolean deep); boolean contains(String path); Object get(String path);
  void set(String path, Object value); ConfigurationSection createSection(String path);
  String getString(String path); String getString(String path, String def);
  boolean getBoolean(String path); boolean getBoolean(String path, boolean def);
  double getDouble(String path); double getDouble(String path, double def);
  long getLong(String path); long getLong(String path, long def);
  List<String> getStringList(String path);
  ConfigurationSection getConfigurationSection(String path); boolean isConfigurationSection(String path);
}
