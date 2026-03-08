package dev.actiongenius.simplepets.model;

import java.util.List;

public record PetConfig(
        String id,
        String displayName,
        String modelId,
        double percentBonus,
        String rarity,
        List<String> lore
) {}