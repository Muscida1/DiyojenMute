package io.papermc.paper.event.player;
public abstract class AbstractChatEvent extends org.bukkit.event.player.PlayerEvent implements org.bukkit.event.Cancellable { private boolean c; protected AbstractChatEvent(org.bukkit.entity.Player p) { super(p); } public final boolean isCancelled(){return c;} public final void setCancelled(boolean v){c=v;} }
