package dev.actiongenius.simplepets.hook;

import dev.actiongenius.simplepets.SimplePets;
import dev.actiongenius.simplepets.model.PetConfig;
import dev.actiongenius.simplepets.model.PetData;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import java.util.List;
import java.text.DecimalFormat; 

public class PAPIExpansion extends PlaceholderExpansion {
    private final SimplePets plugin;
    private final DecimalFormat df = new DecimalFormat("#,##0"); 

    public PAPIExpansion(SimplePets plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "simplepets";
    }

    @Override
    public @NotNull String getAuthor() {
        return "ActionGenius";
    }

    @Override
    public @NotNull String getVersion() {
        return "1.0.0";
    }

    @Override
    public String onPlaceholderRequest(Player player, @NotNull String params) {
        if (params.startsWith("rarity_")) {
            String petId = params.replace("rarity_", "");
            PetConfig config = plugin.getPetRegistry().get(petId);
            return config != null ? config.rarity() : "";
        }
        if (params.startsWith("bonus_")) {
            String petId = params.replace("bonus_", "");
            PetConfig config = plugin.getPetRegistry().get(petId);
            return config != null ? String.valueOf((int) config.percentBonus()) : "0";
        }
        if (params.startsWith("name_")) {
            String petId = params.replace("name_", "");
            PetConfig config = plugin.getPetRegistry().get(petId);
            return config != null ? config.displayName() : "";
        }
        if (params.startsWith("total_exist_")) {
            String petId = params.replace("total_exist_", "");
            return String.valueOf(plugin.getDatabaseManager().getGlobalCount(petId));
        }
        if (params.equals("total_bonus")) {
            return String.valueOf((int) plugin.getPetManager().getTotalPetBonus(player));
        }
        if (params.equals("earned")) {
            List<PetData> pets = plugin.getPetManager().getPlayerPets(player.getUniqueId());
            double total = pets.stream().mapToDouble(PetData::getTotalEarnings).sum();
            return df.format(total); 
        }

        if (params.startsWith("earned_")) {
            String petId = params.replace("earned_", "");
            List<PetData> pets = plugin.getPetManager().getPlayerPets(player.getUniqueId());
            double total = pets.stream()
                    .filter(p -> p.getPetId().equals(petId))
                    .mapToDouble(PetData::getTotalEarnings).sum();
            return df.format(total); 
        }
        return null;
    }
}