package org.bukkit.event.player;
public class AsyncPlayerPreLoginEvent extends org.bukkit.event.Event {
  public enum Result { ALLOWED, KICK_FULL, KICK_BANNED, KICK_WHITELIST, KICK_OTHER }
  private final java.util.UUID id; private final String name; private final Result result;
  public AsyncPlayerPreLoginEvent(java.util.UUID id, String name, Result r) { this.id = id; this.name = name; this.result = r; }
  public Result getLoginResult() { return result; } public java.util.UUID getUniqueId() { return id; } public String getName() { return name; }
}
