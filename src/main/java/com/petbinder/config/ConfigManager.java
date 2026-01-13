package com.petbinder.config;

import com.petbinder.PetBinder;
import org.bukkit.configuration.file.FileConfiguration;

public class ConfigManager {
    private final PetBinder plugin;
    private FileConfiguration config;

    public ConfigManager(PetBinder plugin) {
        this.plugin = plugin;
        this.plugin.saveDefaultConfig();
        this.config = plugin.getConfig();
    }

    public void reloadConfig() {
        plugin.reloadConfig();
        config = plugin.getConfig();
    }

    public String getMessage(String key) {
        String language = config.getString("language", "zh");
        String fullPath = "messages." + language + "." + key;
        String message = config.getString(fullPath, "");
        return message != null ? message : "";
    }

    public String getPrefix() {
        return getMessage("prefix");
    }

    public String getLanguage() {
        return config.getString("language", "zh");
    }

    public void setLanguage(String language) {
        config.set("language", language);
        plugin.saveConfig();
    }

    public String getFormattedMessage(String key) {
        return getPrefix() + getMessage(key);
    }

    public String getFormattedMessage(String key, String... placeholders) {
        String message = getFormattedMessage(key);
        for (int i = 0; i < placeholders.length; i += 2) {
            if (i + 1 < placeholders.length) {
                message = message.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
            }
        }
        return message;
    }

    public String getColoredMessage(String key) {
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', getMessage(key));
    }

    public String getColoredPrefix() {
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', getPrefix());
    }

    public String getColoredFormattedMessage(String key) {
        return getColoredPrefix() + getColoredMessage(key);
    }

    public String getColoredFormattedMessage(String key, String... placeholders) {
        String message = getColoredFormattedMessage(key);
        for (int i = 0; i < placeholders.length; i += 2) {
            if (i + 1 < placeholders.length) {
                message = message.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
            }
        }
        return message;
    }

    // Permission methods
    public int getMaxPetsPerPlayer() {
        return config.getInt("permissions.max-pets-per-player", 0);
    }

    public void setMaxPetsPerPlayer(int max) {
        config.set("permissions.max-pets-per-player", max);
        plugin.saveConfig();
    }

    public boolean isCommandAllowed(String command) {
        return config.getBoolean("permissions.allowed-commands." + command, true);
    }

    public void setCommandAllowed(String command, boolean allowed) {
        config.set("permissions.allowed-commands." + command, allowed);
        plugin.saveConfig();
    }

    public boolean isFeatureAllowed(String feature) {
        return config.getBoolean("permissions.allowed-features." + feature, true);
    }

    public void setFeatureAllowed(String feature, boolean allowed) {
        config.set("permissions.allowed-features." + feature, allowed);
        plugin.saveConfig();
    }

    public boolean isEntityTypeBlocked(String entityType) {
        java.util.List<String> blocked = config.getStringList("permissions.blocked-entity-types");
        return blocked.contains(entityType.toUpperCase());
    }

    public void setEntityTypeBlocked(String entityType, boolean blocked) {
        java.util.List<String> blockedList = config.getStringList("permissions.blocked-entity-types");
        if (blocked) {
            if (!blockedList.contains(entityType.toUpperCase())) {
                blockedList.add(entityType.toUpperCase());
            }
        } else {
            blockedList.remove(entityType.toUpperCase());
        }
        config.set("permissions.blocked-entity-types", blockedList);
        plugin.saveConfig();
    }

    public int getMaxTruckDamage() {
        return config.getInt("permissions.max-truck-damage", 0);
    }

    public void setMaxTruckDamage(int max) {
        config.set("permissions.max-truck-damage", max);
        plugin.saveConfig();
    }
}