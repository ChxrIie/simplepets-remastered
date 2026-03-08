package dev.actiongenius.simplepets.gui;

import dev.actiongenius.simplepets.SimplePets;
import dev.actiongenius.simplepets.model.PetConfig;
import dev.actiongenius.simplepets.model.PetData;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.text.DecimalFormat;
import java.util.*;

public class GuiManager implements Listener {

    private final SimplePets plugin;
    private final NamespacedKey petUuidKey;
    private final Map<UUID, SortMode> sortPreferences = new HashMap<>();
    private final Map<UUID, Integer> pageCache = new HashMap<>();

    private final Map<UUID, UUID> adminViewMap = new HashMap<>();
    private final Map<UUID, UUID> pendingDeletion = new HashMap<>();

    private final Set<UUID> opening = new HashSet<>();
    private final DecimalFormat df = new DecimalFormat("#,##0");
    private enum SortMode {
        HIGHEST_BONUS, LOWEST_BONUS, NEWEST, OLDEST
    }

    public GuiManager(SimplePets plugin) {
        this.plugin = plugin;
        this.petUuidKey = new NamespacedKey(plugin, "pet_uuid");
    }

    public void openGui(Player player) {
        openGui(player, 0, player.getUniqueId());
    }

    public void openAdminGui(Player admin, Player target) {
        adminViewMap.put(admin.getUniqueId(), target.getUniqueId());
        openGui(admin, 0, target.getUniqueId());
    }

    private void openGui(Player viewer, int page, UUID targetUuid) {
        pageCache.put(viewer.getUniqueId(), page);
        int rows = plugin.getConfig().getInt("gui.rows", 6);
        String titleRaw = plugin.getConfig().getString("gui.title", "Pet Manager");

        if (!viewer.getUniqueId().equals(targetUuid)) {
            Player target = Bukkit.getPlayer(targetUuid);
            if (target != null) {
                titleRaw += " (" + target.getName() + ")";
            }
        }

        Component title = plugin.getMessageManager().parse(titleRaw);
        Inventory inv = Bukkit.createInventory(null, rows * 9, title);

        fillBackground(inv);
        setupStaticItems(viewer, inv, targetUuid);
        setupActiveSlots(viewer, inv, targetUuid);

        int totalPages = setupPetStorage(viewer, inv, page, targetUuid);

        setupControlButtons(viewer, inv, page, totalPages, targetUuid);

        opening.add(viewer.getUniqueId());
        viewer.openInventory(inv);
        opening.remove(viewer.getUniqueId());
    }

    private void fillBackground(Inventory inv) {
        ConfigurationSection filler = plugin.getConfig().getConfigurationSection("gui.filler");
        if (filler != null) {
            ItemStack item = createConfigItem(filler, null);
            for (int i = 0; i < inv.getSize(); i++) {
                inv.setItem(i, item);
            }
        }
    }

    private void setupStaticItems(Player viewer, Inventory inv, UUID targetUuid) {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("gui.static-items");
        if (section == null)
            return;

        Player target = Bukkit.getPlayer(targetUuid);
        String targetName = target != null ? target.getName() : "Unknown";

        for (String key : section.getKeys(false)) {
            ConfigurationSection itemSection = section.getConfigurationSection(key);
            if (itemSection == null)
                continue;

            int slot = itemSection.getInt("slot", -1);
            if (slot >= 0 && slot < inv.getSize()) {
                inv.setItem(slot, createConfigItem(itemSection, Map.of("%player%", targetName)));
            }
        }
    }

    private void setupActiveSlots(Player viewer, Inventory inv, UUID targetUuid) {
        List<Integer> slots = plugin.getConfig().getIntegerList("gui.active-slots.slots");
        Map<Integer, UUID> activePets = plugin.getPetManager().getActiveSlots(targetUuid);

        Player target = Bukkit.getPlayer(targetUuid);
        int maxSlots = target != null ? getMaxAllowedSlots(target) : 1;

        for (int i = 0; i < slots.size(); i++) {
            int slotIndex = slots.get(i);

            if (i < maxSlots) {
                if (activePets.containsKey(i)) {
                    UUID pid = activePets.get(i);
                    plugin.getPetManager().getPlayerPets(targetUuid).stream()
                            .filter(p -> p.getUuid().equals(pid))
                            .findFirst()
                            .ifPresent(p -> inv.setItem(slotIndex, createPetItem(p)));
                } else {
                    inv.setItem(slotIndex, createConfigItem(
                            plugin.getConfig().getConfigurationSection("gui.active-slots.unlocked"), null));
                }
            } else {
                inv.setItem(slotIndex,
                        createConfigItem(plugin.getConfig().getConfigurationSection("gui.active-slots.locked"), null));
            }
        }
    }

    private int setupPetStorage(Player viewer, Inventory inv, int page, UUID targetUuid) {
        List<Integer> storageSlots = plugin.getConfig().getIntegerList("gui.storage-slots.slots");
        if (storageSlots.isEmpty())
            return 1;

        List<PetData> pets = new ArrayList<>(plugin.getPetManager().getPlayerPets(targetUuid));
        Map<Integer, UUID> equipped = plugin.getPetManager().getActiveSlots(targetUuid);

        pets.removeIf(p -> equipped.containsValue(p.getUuid()));
        sortPets(targetUuid, pets);

        int petsPerPage = storageSlots.size();
        int totalPages = (int) Math.ceil((double) pets.size() / petsPerPage);
        if (totalPages == 0)
            totalPages = 1;

        int startIndex = page * petsPerPage;

        for (int i = 0; i < petsPerPage; i++) {
            int petIndex = startIndex + i;
            int guiSlot = storageSlots.get(i);

            if (guiSlot >= inv.getSize())
                continue;

            if (petIndex < pets.size()) {
                inv.setItem(guiSlot, createPetItem(pets.get(petIndex)));
            } else {
                ConfigurationSection unoccupied = plugin.getConfig()
                        .getConfigurationSection("gui.storage-slots.unoccupied");
                if (unoccupied != null) {
                    inv.setItem(guiSlot, createConfigItem(unoccupied, null));
                }
            }
        }

        return totalPages;
    }

    private void setupControlButtons(Player viewer, Inventory inv, int page, int totalPages, UUID targetUuid) {
        ConfigurationSection buttons = plugin.getConfig().getConfigurationSection("gui.buttons");
        if (buttons == null)
            return;

        if (buttons.contains("unequip-all")) {
            int slot = buttons.getInt("unequip-all.slot");
            inv.setItem(slot, createConfigItem(buttons.getConfigurationSection("unequip-all"), null));
        }

        if (buttons.contains("sort")) {
            int slot = buttons.getInt("sort.slot");
            SortMode currentMode = sortPreferences.getOrDefault(targetUuid, SortMode.HIGHEST_BONUS);
            String modeDisplay = buttons.getString("sort.modes." + currentMode.name(), currentMode.name());

            inv.setItem(slot, createConfigItem(buttons.getConfigurationSection("sort"), Map.of("%mode%", modeDisplay)));
        }

        if (totalPages > 1) {
            if (page > 0 && buttons.contains("previous-page")) {
                int slot = buttons.getInt("previous-page.slot");
                inv.setItem(slot, createConfigItem(buttons.getConfigurationSection("previous-page"), null));
            }
            if (page < totalPages - 1 && buttons.contains("next-page")) {
                int slot = buttons.getInt("next-page.slot");
                inv.setItem(slot, createConfigItem(buttons.getConfigurationSection("next-page"), null));
            }
        }
    }

    private int getMaxAllowedSlots(Player player) {
        for (int i = 10; i >= 1; i--) {
            if (player.hasPermission("pet.slots." + i))
                return i;
        }
        return 1;
    }

    private void sortPets(UUID targetUuid, List<PetData> pets) {
        SortMode mode = sortPreferences.getOrDefault(targetUuid, SortMode.HIGHEST_BONUS);
        pets.sort((p1, p2) -> {
            PetConfig c1 = plugin.getPetRegistry().get(p1.getPetId());
            PetConfig c2 = plugin.getPetRegistry().get(p2.getPetId());
            if (c1 == null || c2 == null)
                return 0;

            return switch (mode) {
                case HIGHEST_BONUS -> Double.compare(c2.percentBonus(), c1.percentBonus());
                case LOWEST_BONUS -> Double.compare(c1.percentBonus(), c2.percentBonus());
                case NEWEST -> Long.compare(p2.getObtainedAt(), p1.getObtainedAt());
                case OLDEST -> Long.compare(p1.getObtainedAt(), p2.getObtainedAt());
            };
        });
    }

    private ItemStack createConfigItem(ConfigurationSection section, Map<String, String> placeholders) {
        if (section == null)
            return new ItemStack(Material.AIR);
        Material mat = Material.valueOf(section.getString("material", "STONE"));
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();

        if (meta == null)
            return item;

        if (section.contains("name")) {
            String name = section.getString("name");
            String processed = name;
            if (placeholders != null) {
                for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                    processed = processed.replace(entry.getKey(), entry.getValue());
                }
            }
            
            meta.displayName(plugin.getMessageManager().parse(processed)
                    .decoration(TextDecoration.ITALIC, false));
        }

        if (section.contains("lore")) {
            List<String> loreKeys = section.getStringList("lore");
            List<Component> components = new ArrayList<>();
            for (String line : loreKeys) {
                String processed = line;
                if (placeholders != null) {
                    for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                        processed = processed.replace(entry.getKey(), entry.getValue());
                    }
                }
                
                components.add(plugin.getMessageManager().parse(processed)
                        .decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(components);
        }

        if (section.contains("model-data")) {
            meta.setCustomModelData(section.getInt("model-data"));
        }

        if (section.getBoolean("hide-tooltip", false)) {
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            try {
                meta.setHideTooltip(true);
            } catch (NoSuchMethodError ignored) {
            }
        }

        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createPetItem(PetData data) {
        PetConfig config = plugin.getPetRegistry().get(data.getPetId());
        if (config == null)
            return new ItemStack(Material.STONE);

        String matName = plugin.getConfig().getString("pets." + data.getPetId() + ".item", "GOLDEN_HORSE_ARMOR");
        Material material;
        try {
            material = Material.valueOf(matName.toUpperCase());
        } catch (IllegalArgumentException e) {
            material = Material.GOLDEN_HORSE_ARMOR;
        }

        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();

        
        meta.displayName(plugin.getMessageManager().parse(config.displayName())
                .decoration(TextDecoration.ITALIC, false));

        String rarityKey = config.rarity();
        String rarityDisplay = plugin.getConfig().getString("rarities." + rarityKey + ".display", rarityKey);

        List<Component> lore = new ArrayList<>();
        for (String line : config.lore()) {
            String processed = line.replace("%bonus%", String.valueOf((int) config.percentBonus()))
                    .replace("%rarity%", rarityDisplay);
            
            lore.add(plugin.getMessageManager().parse(processed)
                    .decoration(TextDecoration.ITALIC, false));
        }

        
        lore.add(plugin.getMessageManager().getMessage("pet-item-sell-bonus", Map.of(
                        "%bonus%", String.valueOf((int) config.percentBonus())), false)
                .decoration(TextDecoration.ITALIC, false));

        lore.add(plugin.getMessageManager().getMessage("pet-item-earnings", Map.of(
                        "%earnings%", df.format(data.getTotalEarnings())), false)
                .decoration(TextDecoration.ITALIC, false));

        meta.lore(lore);

        int cmd = plugin.getConfig().getInt("pets." + data.getPetId() + ".model-data", 0);
        if (cmd > 0) {
            meta.setCustomModelData(cmd);
        }

        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_DYE);

        meta.getPersistentDataContainer().set(petUuidKey, PersistentDataType.STRING, data.getUuid().toString());
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player viewer))
            return;

        if (!pageCache.containsKey(viewer.getUniqueId()))
            return;

        if (event.getClickedInventory() == null)
            return;
        boolean isTop = event.getClickedInventory() == event.getView().getTopInventory();

        if (!isTop && event.isShiftClick()) {
            event.setCancelled(true);
            return;
        }

        if (!isTop)
            return;

        event.setCancelled(true);

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR)
            return;

        int slot = event.getSlot();
        UUID targetUuid = adminViewMap.getOrDefault(viewer.getUniqueId(), viewer.getUniqueId());
        Player targetPlayer = Bukkit.getPlayer(targetUuid);
        if (targetPlayer == null) {
            plugin.getMessageManager().sendMessage(viewer, "player-not-found");
            viewer.closeInventory();
            return;
        }

        boolean isAdminViewing = !viewer.getUniqueId().equals(targetUuid);

        ConfigurationSection buttons = plugin.getConfig().getConfigurationSection("gui.buttons");

        if (isSlot(buttons, "unequip-all", slot)) {
            plugin.getPetManager().unequipAll(targetPlayer);
            openGui(viewer, 0, targetUuid);
            if (isAdminViewing)
                viewer.sendMessage("§eUnequipped all for target.");
            return;
        }
        if (isSlot(buttons, "sort", slot)) {
            SortMode current = sortPreferences.getOrDefault(targetUuid, SortMode.HIGHEST_BONUS);
            sortPreferences.put(targetUuid, SortMode.values()[(current.ordinal() + 1) % SortMode.values().length]);
            openGui(viewer, 0, targetUuid);
            return;
        }
        if (isSlot(buttons, "next-page", slot)) {
            openGui(viewer, pageCache.getOrDefault(viewer.getUniqueId(), 0) + 1, targetUuid);
            return;
        }
        if (isSlot(buttons, "previous-page", slot)) {
            int current = pageCache.getOrDefault(viewer.getUniqueId(), 0);
            if (current > 0)
                openGui(viewer, current - 1, targetUuid);
            return;
        }

        ConfigurationSection staticItems = plugin.getConfig().getConfigurationSection("gui.static-items");
        if (staticItems != null) {
            for (String key : staticItems.getKeys(false)) {
                if (staticItems.getInt(key + ".slot") == slot) {
                    String cmd = staticItems.getString(key + ".command");
                    if (cmd != null && !cmd.isEmpty() && !isAdminViewing) {
                        viewer.performCommand(cmd.replace("%player%", viewer.getName()));
                    }
                    return;
                }
            }
        }

        List<Integer> activeSlots = plugin.getConfig().getIntegerList("gui.active-slots.slots");
        int activeIndex = activeSlots.indexOf(slot);
        if (activeIndex != -1) {
            int max = getMaxAllowedSlots(targetPlayer);
            if (activeIndex < max) {
                if (plugin.getPetManager().getActiveSlots(targetUuid).containsKey(activeIndex)) {
                    plugin.getPetManager().unequipPet(targetPlayer, activeIndex);
                    openGui(viewer, pageCache.getOrDefault(viewer.getUniqueId(), 0), targetUuid);
                    if (isAdminViewing) {
                        viewer.sendMessage("§eTarget pet unequipped.");
                    } else {
                        plugin.getMessageManager().sendMessage(viewer, "gui-pet-unequipped");
                    }
                }
            } else {
                plugin.getMessageManager().sendMessage(viewer, "gui-slot-locked");
            }
            return;
        }

        if (plugin.getConfig().getIntegerList("gui.storage-slots.slots").contains(slot)) {
            if (clicked.hasItemMeta()
                    && clicked.getItemMeta().getPersistentDataContainer().has(petUuidKey, PersistentDataType.STRING)) {
                String uuidStr = clicked.getItemMeta().getPersistentDataContainer().get(petUuidKey,
                        PersistentDataType.STRING);
                UUID petUuid = UUID.fromString(uuidStr);

                if (isAdminViewing
                        && (event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT)) {
                    if (pendingDeletion.containsKey(viewer.getUniqueId())
                            && pendingDeletion.get(viewer.getUniqueId()).equals(petUuid)) {
                        plugin.getPetManager().removePet(targetUuid, petUuid);
                        pendingDeletion.remove(viewer.getUniqueId());
                        plugin.getMessageManager().sendMessage(viewer, "gui-pet-removed", Map.of(
                                "%pet%", uuidStr,
                                "%player%", targetPlayer.getName()));
                        openGui(viewer, pageCache.getOrDefault(viewer.getUniqueId(), 0), targetUuid);
                    } else {
                        pendingDeletion.put(viewer.getUniqueId(), petUuid);
                        plugin.getMessageManager().sendMessage(viewer, "gui-click-to-remove");
                    }
                    return;
                }

                int freeSlot = getFirstFreeSlot(targetPlayer);
                if (freeSlot != -1) {
                    plugin.getPetManager().getPlayerPets(targetUuid).stream()
                            .filter(p -> p.getUuid().equals(petUuid))
                            .findFirst()
                            .ifPresent(pet -> {
                                plugin.getPetManager().equipPet(targetPlayer, freeSlot, pet);
                                openGui(viewer, pageCache.getOrDefault(viewer.getUniqueId(), 0), targetUuid);
                                if (isAdminViewing) {
                                    viewer.sendMessage("§aPet equipped for target!");
                                } else {
                                    plugin.getMessageManager().sendMessage(viewer, "gui-pet-equipped", Map.of(
                                            "%pet%", plugin.getPetRegistry().get(pet.getPetId()).displayName()));
                                }
                            });
                } else {
                    plugin.getMessageManager().sendMessage(viewer, "gui-no-free-slots");
                }
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (opening.contains(event.getPlayer().getUniqueId())) return;

        pageCache.remove(event.getPlayer().getUniqueId());
        adminViewMap.remove(event.getPlayer().getUniqueId());
        pendingDeletion.remove(event.getPlayer().getUniqueId());
    }

    private boolean isSlot(ConfigurationSection section, String key, int slot) {
        return section != null && section.contains(key) && section.getInt(key + ".slot") == slot;
    }

    private int getFirstFreeSlot(Player player) {
        Map<Integer, UUID> active = plugin.getPetManager().getActiveSlots(player.getUniqueId());
        int max = getMaxAllowedSlots(player);
        for (int i = 0; i < max; i++) {
            if (!active.containsKey(i))
                return i;
        }
        return -1;
    }
}