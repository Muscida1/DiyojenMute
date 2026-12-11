package org.bukkit.configuration.file;
import java.util.*;
import org.bukkit.configuration.ConfigurationSection;
/** TEST SÜRÜMÜ: Bukkit MemorySection davranışını taklit eden Map tabanlı bölüm. */
@SuppressWarnings("unchecked")
public abstract class FileConfiguration implements ConfigurationSection {
  protected final Map<String, Object> data;
  protected FileConfiguration(Map<String, Object> data) { this.data = data; }
  public void save(java.io.File file) throws java.io.IOException {}
  private Map<String, Object> parentOf(String path, boolean create) {
    String[] parts = path.split("\\.");
    Map<String, Object> cur = data;
    for (int i = 0; i < parts.length - 1; i++) {
      Object next = cur.get(parts[i]);
      if (!(next instanceof Map)) { if (!create) return null; next = new LinkedHashMap<String, Object>(); cur.put(parts[i], next); }
      cur = (Map<String, Object>) next;
    }
    return cur;
  }
  private static String last(String path) { return path.substring(path.lastIndexOf('.') + 1); }
  public Object get(String path) { Map<String, Object> p = parentOf(path, false); return p == null ? null : p.get(last(path)); }
  public Set<String> getKeys(boolean deep) { return new LinkedHashSet<>(data.keySet()); }
  public boolean contains(String path) { return get(path) != null; }
  public void set(String path, Object value) { Map<String, Object> p = parentOf(path, true); if (value == null) p.remove(last(path)); else p.put(last(path), value instanceof List<?> l ? new ArrayList<>(l) : value); }
  public ConfigurationSection createSection(String path) { Map<String, Object> m = new LinkedHashMap<>(); parentOf(path, true).put(last(path), m); return new Section(m); }
  public String getString(String path) { return getString(path, null); }
  public String getString(String path, String def) { Object v = get(path); return v != null && !(v instanceof Map) ? v.toString() : def; }
  public boolean getBoolean(String path) { return getBoolean(path, false); }
  public boolean getBoolean(String path, boolean def) { Object v = get(path); return v instanceof Boolean b ? b : def; }
  public double getDouble(String path) { return getDouble(path, 0); }
  public double getDouble(String path, double def) { Object v = get(path); return v instanceof Number n ? n.doubleValue() : def; }
  public long getLong(String path) { return getLong(path, 0); }
  public long getLong(String path, long def) { Object v = get(path); return v instanceof Number n ? n.longValue() : def; }
  public List<String> getStringList(String path) { Object v = get(path); List<String> r = new ArrayList<>(); if (v instanceof List<?> l) for (Object o : l) if (o != null) r.add(String.valueOf(o)); return r; }
  public ConfigurationSection getConfigurationSection(String path) { Object v = get(path); return v instanceof Map ? new Section((Map<String, Object>) v) : null; }
  public boolean isConfigurationSection(String path) { return get(path) instanceof Map; }
  /** Alt bölüm görünümü (aynı Map'i paylaşır). */
  public static final class Section extends FileConfiguration { Section(Map<String, Object> m) { super(m); } }
}
