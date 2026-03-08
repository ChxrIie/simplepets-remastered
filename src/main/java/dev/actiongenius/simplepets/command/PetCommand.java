package dev.actiongenius.simplepets.command;

import dev.actiongenius.simplepets.SimplePets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class PetCommand implements CommandExecutor, TabCompleter {
    private final SimplePets plugin;

    public PetCommand(SimplePets plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player) {
                plugin.getGuiManager().openGui(player);
            } else {
                plugin.getMessageManager().sendMessage(sender, "players-only");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("toggle")) {
            if (sender instanceof Player player) {
                plugin.getPetManager().togglePetVisibility(player);
            } else {
                plugin.getMessageManager().sendMessage(sender, "players-only");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("simplepets.admin")) {
                plugin.getMessageManager().sendMessage(sender, "no-permission");
                return true;
            }
            plugin.reload();
            plugin.getMessageManager().sendMessage(sender, "command-reload-success");
            return true;
        }

        if (args[0].equalsIgnoreCase("give")) {
            if (!sender.hasPermission("simplepets.admin")) {
                plugin.getMessageManager().sendMessage(sender, "no-permission");
                return true;
            }
            if (args.length < 3) {
                plugin.getMessageManager().sendMessage(sender, "invalid-usage");
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                plugin.getMessageManager().sendMessage(sender, "player-not-found");
                return true;
            }
            String petId = args[2];
            if (!plugin.getPetRegistry().containsKey(petId)) {
                plugin.getMessageManager().sendMessage(sender, "invalid-pet-id");
                return true;
            }
            plugin.getPetManager().addPet(target, petId);
            plugin.getMessageManager().sendMessage(sender, "command-give-success", Map.of(
                    "%pet%", petId,
                    "%player%", target.getName()));
            return true;
        }

        if (args[0].equalsIgnoreCase("invsee")) {
            if (!(sender instanceof Player player)) {
                plugin.getMessageManager().sendMessage(sender, "players-only");
                return true;
            }
            if (!player.hasPermission("simplepets.admin")) {
                plugin.getMessageManager().sendMessage(player, "no-permission");
                return true;
            }
            if (args.length < 2) {
                plugin.getMessageManager().sendMessage(player, "invalid-usage");
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target != null) {
                plugin.getGuiManager().openAdminGui(player, target);
            } else {
                plugin.getMessageManager().sendMessage(player, "player-not-found");
            }
            return true;
        }

        plugin.getMessageManager().sendMessage(sender, "invalid-usage");
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            List<String> completions = new ArrayList<>();
            completions.add("toggle");
            if (sender.hasPermission("simplepets.admin")) {
                completions.add("give");
                completions.add("reload");
                completions.add("invsee");
            }
            return completions;
        }
        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("invsee")) {
                return null;
            }
        }
        if (args.length == 3) {
            if (args[0].equalsIgnoreCase("give")) {
                return new ArrayList<>(plugin.getPetRegistry().keySet());
            }
        }
        return Collections.emptyList();
    }
}