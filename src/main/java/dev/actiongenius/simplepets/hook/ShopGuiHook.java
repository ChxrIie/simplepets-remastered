package dev.actiongenius.simplepets.hook;

import dev.actiongenius.simplepets.SimplePets;
import net.brcdev.shopgui.event.ShopPreTransactionEvent;
import net.brcdev.shopgui.shop.ShopManager.ShopAction;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public class ShopGuiHook implements Listener {
  private final SimplePets plugin;
  public ShopGuiHook(SimplePets plugin) {
        this.plugin = plugin;
    }
  @EventHandler
    public void onSell(ShopPreTransactionEvent event) {
        if (event.getShopAction() != ShopAction.SELL && event.getShopAction() != ShopAction.SELL_ALL) return;
      double petBonusPercent = plugin.getPetManager().getTotalPetBonus(event.getPlayer());
      double axMultiplier = 1.0;
        if (plugin.getAxBoostersHook() != null) {
            axMultiplier = plugin.getAxBoostersHook().getMultiplier(event.getPlayer());
        }
      
        double axBonusPercent = (axMultiplier - 1.0) * 100.0;
      double totalBonusPercent = petBonusPercent + axBonusPercent;
      if (totalBonusPercent > 0) {
            double originalPrice = event.getPrice();
            double finalMultiplier = 1.0 + (totalBonusPercent / 100.0);
          double newPrice = originalPrice * finalMultiplier;
            event.setPrice(newPrice);
          
            
            double petEarnings = originalPrice * (petBonusPercent / 100.0);
          if (petEarnings > 0) {
                plugin.getPetManager().addEarnings(event.getPlayer(), petEarnings);
            }
        }
    }
}