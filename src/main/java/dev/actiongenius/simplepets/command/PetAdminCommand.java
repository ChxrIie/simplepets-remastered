package dev.actiongenius.simplepets.command;

import dev.actiongenius.simplepets.SimplePets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class PetAdminCommand implements CommandExecutor, TabCompleter {
  private final SimplePets plugin;
  public PetAdminCommand(SimplePets plugin) {
        this.plugin = plugin;
    }
  @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
            @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().sendMessage(sender, "players-only");
            return true;
        }
      if (!player.hasPermission("simplepets.admin")) {
            plugin.getMessageManager().sendMessage(player, "no-permission");
            return true;
        }
      if (args.length > 0 && args[0].equalsIgnoreCase("view")) {
            if (args.length < 2) {
                plugin.getMessageManager().sendMessage(player, "invalid-usage");
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                plugin.getMessageManager().sendMessage(player, "player-not-found");
                return true;
            }
            
            plugin.getGuiManager().openAdminGui(player, target);
            return true;
        }
      plugin.getMessageManager().sendMessage(player, "invalid-usage");
        return true;
    }
  @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
            @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("simplepets.admin"))
            return Collections.emptyList();
      if (args.length == 1) {
            List<String> completions = new ArrayList<>();
            completions.add("view");
            return completions;
        }
      if (args.length == 2 && args[0].equalsIgnoreCase("view")) {
            return null; 
        }
      return Collections.emptyList();
    }
}
