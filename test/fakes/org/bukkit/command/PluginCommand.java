package org.bukkit.command;
public final class PluginCommand extends Command {
  public CommandExecutor executor; public TabCompleter completer;
  public PluginCommand(String name) { super(name); }
  public void setExecutor(CommandExecutor e) { executor = e; }
  public void setTabCompleter(TabCompleter t) { completer = t; }
}
