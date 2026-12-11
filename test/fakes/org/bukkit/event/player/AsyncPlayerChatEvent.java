package org.bukkit.event.player;
@Deprecated public class AsyncPlayerChatEvent extends PlayerEvent implements org.bukkit.event.Cancellable { private boolean c; public AsyncPlayerChatEvent(org.bukkit.entity.Player p) { super(p); } public boolean isCancelled(){return c;} public void setCancelled(boolean v){c=v;} }
