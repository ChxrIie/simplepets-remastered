package dev.actiongenius.simplepets.hook;

import com.artillexstudios.axboosters.api.AxBoostersAPI;
import com.artillexstudios.axboosters.api.events.AxBoostersLoadEvent;
import com.artillexstudios.axboosters.hooks.booster.BoosterHook;
import com.artillexstudios.axboosters.libs.kyori.adventure.key.Key;
import com.artillexstudios.axboosters.users.User;
import com.artillexstudios.axboosters.users.UserList;
import dev.actiongenius.simplepets.SimplePets;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.NotNull;

public class AxBoostersHook implements Listener, BoosterHook {
  private final SimplePets plugin;
    private final boolean enabled;
  public AxBoostersHook(SimplePets plugin) {
        this.plugin = plugin;
        this.enabled = Bukkit.getPluginManager().isPluginEnabled("AxBoosters");
    }
  @EventHandler
    public void onLoad(AxBoostersLoadEvent event) {
        
        AxBoostersAPI.registerBoosterHook(plugin, this);
    }
  public double getMultiplier(Player player) {
        if (!enabled) return 1.0;
      try {
            
            User user = UserList.getUser(player);
            if (user != null) {
                return user.getBoost(this);
            }
        } catch (Throwable t) {
            
        }
        return 1.0;
    }
  @Override
    public @NotNull Key getKey() {
        
        return Key.key("simplepets", "multiplier");
    }
  @Override
    public @NotNull Material getIcon() {
        return Material.BONE; 
    }
  @Override
    public boolean isPersistent() {
        return true;
    }
}