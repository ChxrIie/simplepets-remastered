package dev.actiongenius.simplepets.gui;

import dev.actiongenius.simplepets.SimplePets;
import dev.actiongenius.simplepets.api.event.PetSellEvent;
import net.brcdev.shopgui.ShopGuiPlusApi;
import net.kyori.adventure.title.Title;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SellGuiManager implements Listener {
    private final SimplePets plugin;
    private Economy economy;
    private final DecimalFormat df = new DecimalFormat("#,##0");
    private FileConfiguration guiConfig;
    private File guiConfigFile;

    public SellGuiManager(SimplePets plugin) {
        this.plugin = plugin;
        setupEconomy();
        loadConfig();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    private void setupEconomy() {
        if (plugin.getServer().getPluginManager().getPlugin("Vault") == null) {
            return;
        }
        RegisteredServiceProvider<Economy> rsp = plugin.getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            economy = rsp.getProvider();
        }
    }

    public void loadConfig() {
        guiConfigFile = new File(plugin.getDataFolder(), "sell-gui.yml");
        if (!guiConfigFile.exists()) {
            plugin.saveResource("sell-gui.yml", false);
        }
        guiConfig = YamlConfiguration.loadConfiguration(guiConfigFile);
    }

    public void openSellGui(Player player) {
        SellHolder holder = new SellHolder(player);
        String title = guiConfig.getString("gui.title", "<green><bold>Sell Items</bold>");
        int size = guiConfig.getInt("gui.size", 54);

        Inventory inv = Bukkit.createInventory(holder, size, plugin.getMessageManager().parse(title));

        
        ItemStack filler = createItemFromConfig("gui.filler");
        List<Integer> fillSlots = guiConfig.getIntegerList("gui.filler.slots");
        for (int slot : fillSlots) {
            if (slot >= 0 && slot < size) {
                inv.setItem(slot, filler);
            }
        }

        
        int confirmSlot = guiConfig.getInt("gui.buttons.confirm.slot", 49);
        inv.setItem(confirmSlot, createItemFromConfig("gui.buttons.confirm"));

        int cancelSlot = guiConfig.getInt("gui.buttons.cancel.slot", 53);
        inv.setItem(cancelSlot, createItemFromConfig("gui.buttons.cancel"));

        player.openInventory(inv);
    }

    private ItemStack createItemFromConfig(String path) {
        String matName = guiConfig.getString(path + ".material", "STONE");
        Material mat = Material.matchMaterial(matName);
        if (mat == null) mat = Material.STONE;

        String name = guiConfig.getString(path + ".name", " ");
        List<String> lore = guiConfig.getStringList(path + ".lore");

        return createItem(mat, name, lore.toArray(new String[0]));
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof SellHolder)) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        int confirmSlot = guiConfig.getInt("gui.buttons.confirm.slot", 49);
        int cancelSlot = guiConfig.getInt("gui.buttons.cancel.slot", 53);
        List<Integer> fillSlots = guiConfig.getIntegerList("gui.filler.slots");

        if (event.getClickedInventory() == event.getView().getTopInventory()) {
            if (fillSlots.contains(event.getSlot())) {
                event.setCancelled(true);
            } else if (event.getSlot() == confirmSlot || event.getSlot() == cancelSlot) {
                event.setCancelled(true);
                player.closeInventory();
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof SellHolder) {
            List<Integer> fillSlots = guiConfig.getIntegerList("gui.filler.slots");
            int confirmSlot = guiConfig.getInt("gui.buttons.confirm.slot", 49);
            int cancelSlot = guiConfig.getInt("gui.buttons.cancel.slot", 53);

            for (int slot : event.getRawSlots()) {
                if (fillSlots.contains(slot) || slot == confirmSlot || slot == cancelSlot) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof SellHolder)) return;
        if (event.getPlayer() instanceof Player player) {
            processSell(player, event.getInventory());
        }
    }

    private void processSell(Player player, Inventory inv) {
        double totalValue = 0.0;
        int totalItemsSold = 0;
        boolean hasItems = false;
        Map<Material, Integer> soldSnapshot = new HashMap<>();

        double petBonusPercent = plugin.getPetManager().getTotalPetBonus(player);
        double axMultiplier = 1.0;
        if (plugin.getAxBoostersHook() != null) {
            axMultiplier = plugin.getAxBoostersHook().getMultiplier(player);
        }

        double axBonusPercent = (axMultiplier - 1.0) * 100.0;
        double totalBonusPercent = petBonusPercent + axBonusPercent;
        double finalMultiplier = 1.0 + (totalBonusPercent / 100.0);

        List<ItemStack> itemsToReturn = new ArrayList<>();

        List<Integer> fillSlots = guiConfig.getIntegerList("gui.filler.slots");
        int confirmSlot = guiConfig.getInt("gui.buttons.confirm.slot", 49);
        int cancelSlot = guiConfig.getInt("gui.buttons.cancel.slot", 53);

        for (int i = 0; i < inv.getSize(); i++) {
            if (fillSlots.contains(i) || i == confirmSlot || i == cancelSlot) continue;

            ItemStack item = inv.getItem(i);
            if (item == null || item.getType().isAir()) continue;
            hasItems = true;

            double stackPrice = ShopGuiPlusApi.getItemStackPriceSell(player, item);
            if (stackPrice > 0) {
                totalValue += stackPrice * finalMultiplier;
                totalItemsSold += item.getAmount();
                soldSnapshot.merge(item.getType(), item.getAmount(), Integer::sum);
            } else {
                itemsToReturn.add(item);
            }
        }

        if (totalItemsSold > 0) {
            if (economy != null) {
                economy.depositPlayer(player, totalValue);
                double basePrice = totalValue / finalMultiplier;
                double petEarnings = basePrice * (petBonusPercent / 100.0);
                if (petEarnings > 0) {
                    plugin.getPetManager().addEarnings(player, petEarnings);
                }

                PetSellEvent event = new PetSellEvent(player, soldSnapshot, totalValue);
                Bukkit.getPluginManager().callEvent(event);

                String formattedTotal = df.format(totalValue);
                String titleText = guiConfig.getString("messages.sold-title", "<green>Sold!</green>");
                String subtitleText = guiConfig.getString("messages.sold-subtitle", "<gray>Sold %amount% for %total%</gray>")
                        .replace("%amount%", String.valueOf(totalItemsSold))
                        .replace("%total%", formattedTotal);

                Title title = Title.title(
                        plugin.getMessageManager().parse(titleText),
                        plugin.getMessageManager().parse(subtitleText)
                );
                player.showTitle(title);

                
                String chatKey = guiConfig.getString("messages.sell-success");
                if (chatKey != null && !chatKey.isEmpty()) {
                    plugin.getMessageManager().sendMessage(player, chatKey, Map.of(
                            "%amount%", String.valueOf(totalItemsSold),
                            "%total%", formattedTotal));
                }

                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
            } else {
                player.sendMessage("§cEconomy error: Vault not found.");
            }
        } else if (hasItems) {
            String msg = guiConfig.getString("messages.sell-no-items");
            if (msg != null) plugin.getMessageManager().sendMessage(player, msg);
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
        }

        if (!itemsToReturn.isEmpty()) {
            for (ItemStack item : itemsToReturn) {
                Map<Integer, ItemStack> leftOver = player.getInventory().addItem(item);
                if (!leftOver.isEmpty()) {
                    leftOver.values().forEach(drop -> player.getWorld().dropItem(player.getLocation(), drop));
                }
            }
        }
        inv.clear();
    }

    private ItemStack createItem(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(plugin.getMessageManager().parse(name));
            List<net.kyori.adventure.text.Component> loreComps = new ArrayList<>();
            for (String l : lore) {
                loreComps.add(plugin.getMessageManager().parse(l));
            }
            meta.lore(loreComps);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static class SellHolder implements InventoryHolder {
        private final Player player;
        public SellHolder(Player player) { this.player = player; }
        @Override public @NotNull Inventory getInventory() { return null; }
    }
}