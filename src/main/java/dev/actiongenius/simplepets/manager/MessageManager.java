package dev.actiongenius.simplepets.manager;

import dev.actiongenius.simplepets.SimplePets;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public class MessageManager {

    private final SimplePets plugin;
    private File file;
    private YamlConfiguration config;
    private final Map<String, String> messageCache = new HashMap<>();
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public MessageManager(SimplePets plugin) {
        this.plugin = plugin;
        loadMessages();
    }

    public void loadMessages() {
        file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);
        messageCache.clear();

        for (String key : config.getKeys(false)) {
            messageCache.put(key, config.getString(key));
        }
    }

    
    public Component getMessage(String key, Map<String, String> placeholders, boolean usePrefix) {
        String msg = messageCache.getOrDefault(key, key);
        if (msg == null)
            return Component.empty();

        if (usePrefix) {
            String prefix = messageCache.getOrDefault("prefix", "");
            if (!key.equals("prefix")) {
                msg = prefix + msg;
            }
        }

        if (placeholders != null) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                msg = msg.replace(entry.getKey(), entry.getValue());
            }
        }

        return parse(msg);
    }

    public Component getMessage(String key, Map<String, String> placeholders) {
        return getMessage(key, placeholders, true);
    }

    public Component getMessage(String key) {
        return getMessage(key, null, true);
    }

    public void sendMessage(CommandSender sender, String key, Map<String, String> placeholders) {
        sender.sendMessage(getMessage(key, placeholders));
    }

    public void sendMessage(CommandSender sender, String key) {
        sendMessage(sender, key, null);
    }

    public Component parse(String text) {
        if (text == null)
            return Component.empty();

        if (text.contains("<") && text.contains(">")) {
            return miniMessage.deserialize(text);
        } else {
            return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
        }
    }
}