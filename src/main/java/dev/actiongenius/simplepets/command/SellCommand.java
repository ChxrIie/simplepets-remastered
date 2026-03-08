package dev.actiongenius.simplepets.command;

import dev.actiongenius.simplepets.SimplePets;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class SellCommand implements CommandExecutor {
  private final SimplePets plugin;
  public SellCommand(SimplePets plugin) {
        this.plugin = plugin;
    }
  @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cOnly players can use this command.");
            return true;
        }
      if (!player.hasPermission("simplepets.sell")) {
            player.sendMessage("§cYou do not have permission to use /sell.");
            return true;
        }
      plugin.getSellGuiManager().openSellGui(player);
        return true;
    }
}