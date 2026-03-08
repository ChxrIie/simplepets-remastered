package dev.actiongenius.simplepets.hook;

import dev.actiongenius.simplepets.SimplePets;
import dev.norska.dsw.api.DeluxeSellwandSellEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public class DSWHook implements Listener {
  private final SimplePets plugin;
  public DSWHook(SimplePets plugin) {
        this.plugin = plugin;
    }
  @EventHandler
    public void onSellWand(DeluxeSellwandSellEvent event) {
        if (event.isCancelled()) return;
      double petBonusPercent = plugin.getPetManager().getTotalPetBonus(event.getPlayer());
      double axMultiplier = 1.0;
        if (plugin.getAxBoostersHook() != null) {
            axMultiplier = plugin.getAxBoostersHook().getMultiplier(event.getPlayer());
        }
      double axBonusPercent = (axMultiplier - 1.0) * 100.0;
        double totalBonusPercent = petBonusPercent + axBonusPercent;
      if (totalBonusPercent > 0) {
            double original = event.getMoney();
            double finalMultiplier = 1.0 + (totalBonusPercent / 100.0);
          double newAmount = original * finalMultiplier;
            event.setMoney(newAmount);
          double petEarnings = original * (petBonusPercent / 100.0);
            if (petEarnings > 0) {
                plugin.getPetManager().addEarnings(event.getPlayer(), petEarnings);
            }
        }
    }
}