package dev.actiongenius.simplepets.api.event;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.Map;

public class PetSellEvent extends Event {

    private static final HandlerList handlers = new HandlerList();
    private final Player player;
    private final Map<Material, Integer> soldItems;
    private final double totalMoney;

    public PetSellEvent(Player player, Map<Material, Integer> soldItems, double totalMoney) {
        this.player = player;
        this.soldItems = soldItems;
        this.totalMoney = totalMoney;
    }

    public Player getPlayer() {
        return player;
    }

    public Map<Material, Integer> getSoldItems() {
        return soldItems;
    }

    public double getTotalMoney() {
        return totalMoney;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }
}