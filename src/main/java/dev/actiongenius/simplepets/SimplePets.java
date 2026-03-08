package dev.actiongenius.simplepets;

import dev.actiongenius.simplepets.command.PetAdminCommand;
import dev.actiongenius.simplepets.command.PetCommand;
import dev.actiongenius.simplepets.command.SellCommand;
import dev.actiongenius.simplepets.database.DatabaseManager;
import dev.actiongenius.simplepets.gui.GuiManager;
import dev.actiongenius.simplepets.gui.SellGuiManager;
import dev.actiongenius.simplepets.hook.AxBoostersHook;
import dev.actiongenius.simplepets.hook.DSWHook;
import dev.actiongenius.simplepets.hook.PAPIExpansion;
import dev.actiongenius.simplepets.hook.ShopGuiHook;
import dev.actiongenius.simplepets.hook.ZithiumHook;
import dev.actiongenius.simplepets.manager.MessageManager;
import dev.actiongenius.simplepets.manager.PetManager;
import dev.actiongenius.simplepets.model.PetConfig;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;

public class SimplePets extends JavaPlugin {
    private static SimplePets instance;
    private DatabaseManager databaseManager;
    private PetManager petManager;
    private GuiManager guiManager;
    private SellGuiManager sellGuiManager;
    private MessageManager messageManager;
    private AxBoostersHook axBoostersHook;
    private final Map<String, PetConfig> petRegistry = new HashMap<>();

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        loadPetRegistry();
        messageManager = new MessageManager(this);
        databaseManager = new DatabaseManager(this);
        petManager = new PetManager(this);
        guiManager = new GuiManager(this);
        sellGuiManager = new SellGuiManager(this);

        getCommand("pets").setExecutor(new PetCommand(this));
        getCommand("petadmin").setExecutor(new PetAdminCommand(this));

        if (getCommand("sell") != null) {
            getCommand("sell").setExecutor(new SellCommand(this));
        }
        if (getCommand("sellgui") != null) {
            getCommand("sellgui").setExecutor(new SellCommand(this));
        }

        getServer().getPluginManager().registerEvents(guiManager, this);

        if (getServer().getPluginManager().isPluginEnabled("ShopGUIPlus")) {
            getServer().getPluginManager().registerEvents(new ShopGuiHook(this), this);
        }
        if (getServer().getPluginManager().isPluginEnabled("ZithiumCollectors")) {
            getServer().getPluginManager().registerEvents(new ZithiumHook(this), this);
            getLogger().info("Hooked into ZithiumCollectors!");
        }
        if (getServer().getPluginManager().isPluginEnabled("DeluxeSellwands")) {
            getServer().getPluginManager().registerEvents(new DSWHook(this), this);
            getLogger().info("Hooked into DeluxeSellwands!");
        }
        if (getServer().getPluginManager().isPluginEnabled("AxBoosters")) {
            this.axBoostersHook = new AxBoostersHook(this);
            getServer().getPluginManager().registerEvents(this.axBoostersHook, this);
            getLogger().info("Hooked into AxBoosters!");
        }
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new PAPIExpansion(this).register();
        }
    }

    @Override
    public void onDisable() {
        if (petManager != null) {
            petManager.shutdown();
        }
        if (databaseManager != null) {
            databaseManager.shutdown();
        }
    }

    public void reload() {
        reloadConfig();
        loadPetRegistry();
        if (messageManager != null) {
            messageManager.loadMessages();
        }
        if (sellGuiManager != null) {
            sellGuiManager.loadConfig();
        }
    }

    private void loadPetRegistry() {
        petRegistry.clear();
        ConfigurationSection section = getConfig().getConfigurationSection("pets");
        if (section == null) return;

        for (String key : section.getKeys(false)) {
            ConfigurationSection petSection = section.getConfigurationSection(key);
            if (petSection == null) continue;
            PetConfig config = new PetConfig(
                    key,
                    petSection.getString("display", key),
                    petSection.getString("model-id", "missing"),
                    petSection.getDouble("percent-bonus", 0.0),
                    petSection.getString("rarity", "COMMON"),
                    petSection.getStringList("lore"));
            petRegistry.put(key, config);
        }
    }

    public static SimplePets getInstance() {
        return instance;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public PetManager getPetManager() {
        return petManager;
    }

    public GuiManager getGuiManager() {
        return guiManager;
    }

    public SellGuiManager getSellGuiManager() {
        return sellGuiManager;
    }

    public MessageManager getMessageManager() {
        return messageManager;
    }

    public Map<String, PetConfig> getPetRegistry() {
        return petRegistry;
    }

    public AxBoostersHook getAxBoostersHook() {
        return axBoostersHook;
    }
}