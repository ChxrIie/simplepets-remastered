package dev.actiongenius.simplepets.manager;

import dev.actiongenius.simplepets.SimplePets;
import dev.actiongenius.simplepets.model.PetConfig;
import dev.actiongenius.simplepets.model.PetData;
import com.ticxo.modelengine.api.ModelEngineAPI;
import com.ticxo.modelengine.api.model.ActiveModel;
import com.ticxo.modelengine.api.model.ModeledEntity;
import com.ticxo.modelengine.api.entity.BaseEntity;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PetManager implements Listener {
    private final SimplePets plugin;
    private final Map<UUID, List<PetData>> playerStorage = new ConcurrentHashMap<>();
    private final Map<UUID, Map<Integer, UUID>> activeSlotCache = new ConcurrentHashMap<>();
    private final Map<UUID, Map<Integer, ActivePet>> activePets = new ConcurrentHashMap<>();
    
    private final Set<UUID> hiddenPetsPlayers = ConcurrentHashMap.newKeySet();

    private static class ActivePet {
        final ModeledEntity model;
        final TextDisplay hologram;
        public ActivePet(ModeledEntity model, TextDisplay hologram) {
            this.model = model;
            this.hologram = hologram;
        }
    }

    public PetManager(SimplePets plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        startMovementTask();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        plugin.getDatabaseManager().loadPets(uid).thenAccept(pets -> {
            playerStorage.put(uid, pets);
            plugin.getDatabaseManager().loadActiveSlots(uid).thenAccept(slots -> {
                activeSlotCache.put(uid, slots);
                Bukkit.getScheduler().runTask(plugin, () -> spawnActivePets(event.getPlayer()));
            });
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        despawnPets(event.getPlayer().getUniqueId());
        playerStorage.remove(event.getPlayer().getUniqueId());
        activeSlotCache.remove(event.getPlayer().getUniqueId());
        activePets.remove(event.getPlayer().getUniqueId());
        hiddenPetsPlayers.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (event.getPlayer().isOnline()) {
                respawnPets(event.getPlayer());
            }
        }, 10L);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        despawnPets(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (event.getPlayer().isOnline()) {
                respawnPets(event.getPlayer());
            }
        }, 20L);
    }

    public void togglePetVisibility(Player player) {
        UUID uuid = player.getUniqueId();
        if (hiddenPetsPlayers.contains(uuid)) {
            hiddenPetsPlayers.remove(uuid);
            
            plugin.getMessageManager().sendMessage(player, "pets-shown", Map.of());
            updateVisibilityFor(player, true);
        } else {
            hiddenPetsPlayers.add(uuid);
            
            plugin.getMessageManager().sendMessage(player, "pets-hidden", Map.of());
            updateVisibilityFor(player, false);
        }
    }

    private void updateVisibilityFor(Player viewer, boolean visible) {
        
        for (Map.Entry<UUID, Map<Integer, ActivePet>> entry : activePets.entrySet()) {
            if (entry.getKey().equals(viewer.getUniqueId())) continue; 

            for (ActivePet pet : entry.getValue().values()) {
                BaseEntity<?> base = pet.model.getBase();
                if (base != null && base.getOriginal() instanceof Entity bukkitEntity) {
                    if (visible) {
                        viewer.showEntity(plugin, bukkitEntity);
                    } else {
                        viewer.hideEntity(plugin, bukkitEntity);
                    }
                }
                if (pet.hologram != null) {
                    if (visible) {
                        viewer.showEntity(plugin, pet.hologram);
                    } else {
                        viewer.hideEntity(plugin, pet.hologram);
                    }
                }
            }
        }
    }

    public void addPet(Player player, String petId) {
        PetConfig config = plugin.getPetRegistry().get(petId);
        if (config == null) return;
        PetData data = new PetData(UUID.randomUUID(), petId, System.currentTimeMillis(), 0);
        List<PetData> storage = playerStorage.computeIfAbsent(player.getUniqueId(), k -> new ArrayList<>());
        storage.add(data);
        plugin.getDatabaseManager().savePetAsync(player.getUniqueId(), data);
    }

    public void removePet(UUID playerUuid, UUID petUuid) {
        List<PetData> storage = playerStorage.get(playerUuid);
        if (storage != null) {
            storage.removeIf(p -> p.getUuid().equals(petUuid));
        }
        Map<Integer, UUID> slots = activeSlotCache.get(playerUuid);
        if (slots != null && slots.containsValue(petUuid)) {
            slots.values().remove(petUuid);
            plugin.getDatabaseManager().updateActiveSlotsAsync(playerUuid, slots);
            Player player = Bukkit.getPlayer(playerUuid);
            if (player != null)
                respawnPets(player);
        }
        plugin.getDatabaseManager().deletePetAsync(petUuid);
    }

    public void equipPet(Player player, int slot, PetData pet) {
        Map<Integer, UUID> slots = activeSlotCache.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());
        slots.put(slot, pet.getUuid());
        plugin.getDatabaseManager().updateActiveSlotsAsync(player.getUniqueId(), slots);
        respawnPets(player);
    }

    public void unequipPet(Player player, int slot) {
        Map<Integer, UUID> slots = activeSlotCache.get(player.getUniqueId());
        if (slots != null) {
            slots.remove(slot);
            plugin.getDatabaseManager().updateActiveSlotsAsync(player.getUniqueId(), slots);
            respawnPets(player);
        }
    }

    public void unequipAll(Player player) {
        Map<Integer, UUID> slots = activeSlotCache.get(player.getUniqueId());
        if (slots != null) {
            slots.clear();
            plugin.getDatabaseManager().updateActiveSlotsAsync(player.getUniqueId(), slots);
            despawnPets(player.getUniqueId());
        }
    }

    private void respawnPets(Player player) {
        despawnPets(player.getUniqueId());
        spawnActivePets(player);
    }

    private void spawnActivePets(Player player) {
        despawnPets(player.getUniqueId());
        Map<Integer, UUID> slots = activeSlotCache.get(player.getUniqueId());
        if (slots == null || slots.isEmpty()) return;
        List<PetData> storage = playerStorage.get(player.getUniqueId());
        if (storage == null) return;

        Map<Integer, ActivePet> playerEntities = new ConcurrentHashMap<>();
        boolean hologramEnabled = plugin.getConfig().getBoolean("hologram.enabled", true);
        double hologramHeight = plugin.getConfig().getDouble("hologram.height-offset", 1.2);
        List<String> hologramLines = plugin.getConfig().getStringList("hologram.lines");

        for (Map.Entry<Integer, UUID> entry : slots.entrySet()) {
            int slotIndex = entry.getKey();
            UUID petUuid = entry.getValue();
            Optional<PetData> petOpt = storage.stream().filter(p -> p.getUuid().equals(petUuid)).findFirst();
            if (petOpt.isEmpty()) continue;
            PetData petData = petOpt.get();
            PetConfig config = plugin.getPetRegistry().get(petData.getPetId());
            if (config == null) continue;

            ArmorStand stand = player.getWorld().spawn(player.getLocation(), ArmorStand.class, as -> {
                as.setVisible(false);
                as.setGravity(false);
                as.setInvulnerable(true);
                as.setSmall(true);
                as.setMarker(true);
                as.setPersistent(false);
            });

            ModeledEntity modeledEntity = ModelEngineAPI.createModeledEntity(stand);
            modeledEntity.setBaseEntityVisible(false);
            ActiveModel model = ModelEngineAPI.createActiveModel(config.modelId());
            modeledEntity.addModel(model, true);

            TextDisplay display = null;
            if (hologramEnabled && !hologramLines.isEmpty()) {
                String rarityKey = config.rarity();
                String rarityDisplay = plugin.getConfig().getString("rarities." + rarityKey + ".display", rarityKey);

                display = player.getWorld().spawn(stand.getLocation(), TextDisplay.class, td -> {
                    td.setBillboard(Display.Billboard.CENTER);
                    td.setPersistent(false);
                    String colorStr = plugin.getConfig().getString("hologram.background-color", "0,0,0,0");
                    String[] rgb = colorStr.split(",");
                    if (rgb.length == 4) {
                        try {
                            td.setBackgroundColor(Color.fromARGB(
                                    Integer.parseInt(rgb[3]),
                                    Integer.parseInt(rgb[0]),
                                    Integer.parseInt(rgb[1]),
                                    Integer.parseInt(rgb[2])));
                        } catch (NumberFormatException ignored) {}
                    }
                    Component fullText = Component.empty();
                    for (int i = 0; i < hologramLines.size(); i++) {
                        String line = hologramLines.get(i);
                        String p = line.replace("%display_name%", config.displayName())
                                .replace("%bonus%", String.valueOf((int) config.percentBonus()))
                                .replace("%rarity%", rarityDisplay);
                        Component lineComp = plugin.getMessageManager().parse(p);
                        fullText = fullText.append(lineComp);
                        if (i < hologramLines.size() - 1)
                            fullText = fullText.append(Component.text("\n"));
                    }
                    td.text(fullText);
                    Transformation t = td.getTransformation();
                    t.getTranslation().set(0, (float) hologramHeight, 0);
                    td.setTransformation(t);
                });
            }

            
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.equals(player)) continue;
                if (hiddenPetsPlayers.contains(p.getUniqueId())) {
                    p.hideEntity(plugin, stand);
                    if (display != null) {
                        p.hideEntity(plugin, display);
                    }
                }
            }

            playerEntities.put(slotIndex, new ActivePet(modeledEntity, display));
        }

        if (!playerEntities.isEmpty()) {
            activePets.put(player.getUniqueId(), playerEntities);
        }
    }

    private void despawnPets(UUID playerUuid) {
        Map<Integer, ActivePet> entities = activePets.remove(playerUuid);
        if (entities != null) {
            for (ActivePet pet : entities.values()) {
                try {
                    
                    if (pet.model != null) {
                        pet.model.destroy();
                    }
                } catch (Exception e) {
                    
                    if (!(e instanceof ConcurrentModificationException)) {
                        e.printStackTrace();
                    }
                }

                try {
                    BaseEntity<?> base = pet.model.getBase();
                    if (base != null && base.getOriginal() instanceof Entity bukkitEntity) {
                        bukkitEntity.remove();
                    }
                } catch (Exception ignored) {
                }
                if (pet.hologram != null) {
                    pet.hologram.remove();
                }
            }
        }
    }

    private void startMovementTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            double distanceBehind = plugin.getConfig().getDouble("pet-placement.distance-behind", 2.5);
            double gapBetweenPets = plugin.getConfig().getDouble("pet-placement.gap-between", 1.3);
            double sideHeightOffset = plugin.getConfig().getDouble("pet-placement.side-height-offset", 0.5);
            double vShapeDepth = plugin.getConfig().getDouble("pet-placement.v-shape-depth", 1.0);

            for (Map.Entry<UUID, Map<Integer, ActivePet>> entry : activePets.entrySet()) {
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player == null || !player.isOnline()) continue;

                Map<Integer, ActivePet> pets = entry.getValue();
                Location playerLoc = player.getLocation();
                Vector dir = playerLoc.getDirection().setY(0).normalize();
                Vector left = dir.clone().crossProduct(new Vector(0, 1, 0)).normalize();

                for (Map.Entry<Integer, ActivePet> petEntry : pets.entrySet()) {
                    int slot = petEntry.getKey();
                    ActivePet activePet = petEntry.getValue();
                    BaseEntity<?> base = activePet.model.getBase();
                    if (base == null) continue;
                    Object original = base.getOriginal();
                    if (!(original instanceof Entity bukkitEntity)) continue;
                    if (!bukkitEntity.isValid()) continue;

                    double sideOffset = 0;
                    double verticalOffset = 0;
                    double depthOffset = distanceBehind;

                    switch (slot) {
                        case 0: sideOffset = 0; break;
                        case 1: sideOffset = -gapBetweenPets; verticalOffset = sideHeightOffset; break;
                        case 2: sideOffset = gapBetweenPets; verticalOffset = sideHeightOffset; break;
                        case 3: sideOffset = -(gapBetweenPets * 1.8); depthOffset += vShapeDepth; verticalOffset = sideHeightOffset * 1.5; break;
                        case 4: sideOffset = (gapBetweenPets * 1.8); depthOffset += vShapeDepth; verticalOffset = sideHeightOffset * 1.5; break;
                    }

                    Location target = playerLoc.clone()
                            .subtract(dir.clone().multiply(depthOffset))
                            .add(left.clone().multiply(sideOffset));
                    target.setY(playerLoc.getY() + verticalOffset);

                    Location current = bukkitEntity.getLocation();
                    if (current.getWorld() == null || target.getWorld() == null || !current.getWorld().equals(target.getWorld())) continue;

                    double distSq = current.distanceSquared(target);
                    if (distSq > 400) {
                        bukkitEntity.teleport(target);
                        if (activePet.hologram != null) activePet.hologram.teleport(target);
                        continue;
                    }

                    if (distSq > 0.05) {
                        double factor = 0.15;
                        Vector move = target.toVector().subtract(current.toVector());
                        Location newLoc = current.clone().add(move.multiply(factor));
                        newLoc.setDirection(playerLoc.getDirection());
                        bukkitEntity.teleport(newLoc);
                        if (activePet.hologram != null) {
                            Location holoLoc = newLoc.clone();
                            holoLoc.setYaw(0);
                            holoLoc.setPitch(0);
                            activePet.hologram.teleport(holoLoc);
                        }
                    } else {
                        if (activePet.hologram != null) {
                            Location holoLoc = current.clone();
                            holoLoc.setYaw(0);
                            holoLoc.setPitch(0);
                            activePet.hologram.teleport(holoLoc);
                        }
                    }
                }
            }
        }, 0L, 1L);
    }

    public List<PetData> getPlayerPets(UUID uuid) {
        return playerStorage.getOrDefault(uuid, Collections.emptyList());
    }

    public Map<Integer, UUID> getActiveSlots(UUID uuid) {
        return activeSlotCache.getOrDefault(uuid, Collections.emptyMap());
    }

    public double getTotalPetBonus(Player player) {
        Map<Integer, UUID> slots = activeSlotCache.get(player.getUniqueId());
        if (slots == null) return 0.0;
        List<PetData> pets = playerStorage.get(player.getUniqueId());
        if (pets == null) return 0.0;
        double totalBonus = 0.0;
        for (UUID uuid : slots.values()) {
            for (PetData pet : pets) {
                if (pet.getUuid().equals(uuid)) {
                    PetConfig config = plugin.getPetRegistry().get(pet.getPetId());
                    if (config != null) totalBonus += config.percentBonus();
                }
            }
        }
        return totalBonus;
    }

    public void addEarnings(Player player, double amount) {
        Map<Integer, UUID> slots = activeSlotCache.get(player.getUniqueId());
        if (slots == null || slots.isEmpty()) return;
        List<PetData> pets = playerStorage.get(player.getUniqueId());
        if (pets == null) return;
        double split = amount / slots.size();
        for (UUID uuid : slots.values()) {
            pets.stream().filter(p -> p.getUuid().equals(uuid)).findFirst().ifPresent(p -> {
                p.addEarnings(split);
                plugin.getDatabaseManager().savePetAsync(player.getUniqueId(), p);
            });
        }
    }

    public void shutdown() {
        activePets.values().forEach(map -> map.values().forEach(pet -> {
            try {
                pet.model.destroy();
            } catch (Exception ignored) {}
            try {
                if (pet.model.getBase().getOriginal() instanceof Entity bukkitEntity) {
                    bukkitEntity.remove();
                }
            } catch (Exception ignored) {}
            if (pet.hologram != null) pet.hologram.remove();
        }));
        activePets.clear();
        hiddenPetsPlayers.clear();
    }
}