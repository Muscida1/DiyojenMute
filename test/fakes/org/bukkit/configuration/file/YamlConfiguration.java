package org.bukkit.configuration.file;
import java.io.File;
import java.util.*;
/** TEST SÜRÜMÜ: dosyalar diske değil FILES kaydına yazılır/okunur. */
@SuppressWarnings("unchecked")
public class YamlConfiguration extends FileConfiguration {
  public static final Map<String, Map<String, Object>> FILES = new HashMap<>();
  public static final Map<String, Map<String, Object>> RESOURCES = new HashMap<>();
  public static int saveCount;
  public YamlConfiguration(Map<String, Object> data) { super(data); }
  public static YamlConfiguration loadConfiguration(File file) {
    Map<String, Object> d = FILES.get(file.getAbsolutePath());
    return new YamlConfiguration(d == null ? new LinkedHashMap<>() : deepCopy(d));
  }
  @Override public void save(File file) { FILES.put(file.getAbsolutePath(), deepCopy(data)); saveCount++; }
  public static Map<String, Object> deepCopy(Map<String, Object> m) {
    Map<String, Object> r = new LinkedHashMap<>();
    if (m == null) return r;
    for (Map.Entry<String, Object> e : m.entrySet()) {
      Object v = e.getValue();
      r.put(e.getKey(), v instanceof Map ? deepCopy((Map<String, Object>) v) : v instanceof List<?> l ? new ArrayList<>(l) : v);
    }
    return r;
  }
}
