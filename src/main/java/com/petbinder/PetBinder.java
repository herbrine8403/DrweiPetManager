package com.petbinder;

import com.petbinder.commands.PetCommand;
import com.petbinder.commands.PetTabCompleter;
import com.petbinder.config.ConfigManager;
import com.petbinder.listeners.PetListener;
import com.petbinder.managers.DataManager;
import com.petbinder.managers.PetManager;
import com.petbinder.managers.TeamManager;
import org.bukkit.plugin.java.JavaPlugin;

public class PetBinder extends JavaPlugin {

    private PetManager petManager;
    private TeamManager teamManager;
    private ConfigManager configManager;
    private DataManager dataManager;
    private PetListener petListener;
    private int autoSaveTaskId = -1;

    @Override
    public void onEnable() {
        // Initialize managers
        this.configManager = new ConfigManager(this);
        this.petManager = new PetManager(this);
        this.teamManager = new TeamManager(this);
        this.dataManager = new DataManager(this, petManager);

        // Load saved pet data
        dataManager.loadPets();

        // Register commands
        getCommand("pet").setExecutor(new PetCommand(this));
        getCommand("pet").setTabCompleter(new PetTabCompleter());

        // Register listeners
        this.petListener = new PetListener(this);
        getServer().getPluginManager().registerEvents(petListener, this);

        // Start auto-save task (save every 5 minutes)
        // Note: Must run on main thread because savePets() calls getEntities()
        autoSaveTaskId = getServer().getScheduler().runTaskTimer(
            this,
            this::savePets,
            6000L, // 5 minutes (300 seconds * 20 ticks)
            6000L
        ).getTaskId();

        getLogger().info("Drwei's PetManager has been enabled!");
    }

    @Override
    public void onDisable() {
        // Cancel auto-save task
        if (autoSaveTaskId != -1) {
            getServer().getScheduler().cancelTask(autoSaveTaskId);
        }

        // Save pet data before disabling
        savePets();

        // Clean up
        if (petListener != null) {
            petListener.stopMovementTask();
        }

        getLogger().info("Drwei's PetManager has been disabled!");
    }

    /**
     * Save pet data
     */
    public void savePets() {
        if (dataManager != null) {
            dataManager.savePets();
        }
    }

    public PetManager getPetManager() {
        return petManager;
    }

    public TeamManager getTeamManager() {
        return teamManager;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public DataManager getDataManager() {
        return dataManager;
    }
}