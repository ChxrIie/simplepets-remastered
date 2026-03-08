package dev.actiongenius.simplepets.hook;

import dev.actiongenius.simplepets.SimplePets;
import net.zithium.collectors.events.CollectorAutoSellEvent;
import net.zithium.collectors.events.CollectorSellAllEvent;
import net.zithium.collectors.events.CollectorSellEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public class ZithiumHook implements Listener {
  private final SimplePets plugin;
  public ZithiumHook(SimplePets plugin) {
        this.plugin = plugin;
    }
  @EventHandler
    public void onCollectorSell(CollectorSellEvent event) {
        applyMultiplier(event.getPlayer(), event.getTotalWorth(), event::setTotalWorth);
    }
  @EventHandler
    public void onCollectorSellAll(CollectorSellAllEvent event) {
        applyMultiplier(event.getPlayer(), event.getTotalWorth(), event::setTotalWorth);
    }
  @EventHandler
    public void onCollectorAutoSell(CollectorAutoSellEvent event) {
        applyMultiplier(event.getPlayer(), event.getTotalWorth(), event::setTotalWorth);
    }
  private void applyMultiplier(Player player, double originalWorth, java.util.function.Consumer<Double> updateWorth) {
        double petBonusPercent = plugin.getPetManager().getTotalPetBonus(player);
      double axMultiplier = 1.0;
        if (plugin.getAxBoostersHook() != null) {
            axMultiplier = plugin.getAxBoostersHook().getMultiplier(player);
        }
      double axBonusPercent = (axMultiplier - 1.0) * 100.0;
        double totalBonusPercent = petBonusPercent + axBonusPercent;
      if (totalBonusPercent > 0) {
            double finalMultiplier = 1.0 + (totalBonusPercent / 100.0);
            double newWorth = originalWorth * finalMultiplier;
            updateWorth.accept(newWorth);
          double petEarnings = originalWorth * (petBonusPercent / 100.0);
            if (petEarnings > 0) {
                plugin.getPetManager().addEarnings(player, petEarnings);
            }
        }
    }
}