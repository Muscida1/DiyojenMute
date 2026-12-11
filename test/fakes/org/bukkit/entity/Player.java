package org.bukkit.entity;
public interface Player extends Entity, org.bukkit.OfflinePlayer { java.util.UUID getUniqueId(); String getName(); void sendTitle(String title, String subtitle, int fadeIn, int stay, int fadeOut); default void playSound(Entity entity, String sound, float volume, float pitch) {} }
