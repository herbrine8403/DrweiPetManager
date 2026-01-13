package com.petbinder.managers;

import com.petbinder.PetBinder;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

public class DataManager {
    private final PetBinder plugin;
    private final File dataFile;
    private final PetManager petManager;

    public DataManager(PetBinder plugin, PetManager petManager) {
        this.plugin = plugin;
        this.petManager = petManager;
        this.dataFile = new File(plugin.getDataFolder(), "pets.yml");
        createDataFile();
    }

    private void createDataFile() {
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
                plugin.getLogger().info("Created pets data file: " + dataFile.getName());
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to create pets data file!", e);
            }
        }
    }

    /**
     * Save all pet data to file
     */
    public void savePets() {
        FileConfiguration config = new YamlConfiguration();
        
        int savedCount = 0;
        
        // Save all pets from PetManager
        for (Map.Entry<UUID, UUID> entry : petManager.getPetOwners().entrySet()) {
            UUID petUuid = entry.getKey();
            UUID ownerUuid = entry.getValue();
            
            // Find the pet entity
            LivingEntity pet = findPetEntity(petUuid);
            if (pet == null) {
                continue;
            }
            
            PetManager.PetInfo info = petManager.getPetInfo(pet);
            if (info == null) {
                continue;
            }
            
            String path = "pets." + petUuid.toString();
            
            // Save basic info
            config.set(path + ".owner", ownerUuid.toString());
            config.set(path + ".name", info.getName());
            config.set(path + ".color", info.getColor());
            config.set(path + ".type", info.getType());
            config.set(path + ".is_public", info.isPublic());
            config.set(path + ".behavior", info.getBehavior());
            
            // Save location
            Location loc = pet.getLocation();
            config.set(path + ".world", loc.getWorld().getName());
            config.set(path + ".x", loc.getX());
            config.set(path + ".y", loc.getY());
            config.set(path + ".z", loc.getZ());
            config.set(path + ".yaw", loc.getYaw());
            config.set(path + ".pitch", loc.getPitch());
            
            // Save attributes
            Map<org.bukkit.attribute.Attribute, Double> attributes = petManager.getPetAttributes(pet);
            if (attributes != null && !attributes.isEmpty()) {
                List<String> attrList = new ArrayList<>();
                for (Map.Entry<org.bukkit.attribute.Attribute, Double> attrEntry : attributes.entrySet()) {
                    attrList.add(attrEntry.getKey().name() + ":" + attrEntry.getValue());
                }
                config.set(path + ".attributes", attrList);
            }
            
            // Save special modes
            config.set(path + ".invincible", petManager.isPetInvincible(pet));
            config.set(path + ".truck", petManager.isPetTruck(pet));
            config.set(path + ".truck_min_speed", petManager.getPetTruckMinSpeed(pet));
            config.set(path + ".truck_seckill", petManager.isPetTruckSeckill(pet));
            config.set(path + ".rideable", petManager.isPetRideable(pet));
            
            // Save potion effects
            List<String> effects = new ArrayList<>();
            for (org.bukkit.potion.PotionEffect effect : pet.getActivePotionEffects()) {
                effects.add(effect.getType().getName() + ":" + effect.getDuration() + ":" + effect.getAmplifier());
            }
            if (!effects.isEmpty()) {
                config.set(path + ".effects", effects);
            }
            
            savedCount++;
        }
        
        // Save dead pets
        Map<UUID, List<PetManager.DeadPetInfo>> allDeadPets = new HashMap<>();
        for (org.bukkit.entity.Player player : plugin.getServer().getOnlinePlayers()) {
            List<PetManager.DeadPetInfo> playerDeadPets = petManager.getDeadPets(player);
            if (!playerDeadPets.isEmpty()) {
                allDeadPets.put(player.getUniqueId(), playerDeadPets);
            }
        }
        
        for (Map.Entry<UUID, List<PetManager.DeadPetInfo>> entry : allDeadPets.entrySet()) {
            UUID ownerUuid = entry.getKey();
            List<PetManager.DeadPetInfo> deadPets = entry.getValue();
            
            for (int i = 0; i < deadPets.size(); i++) {
                PetManager.DeadPetInfo deadInfo = deadPets.get(i);
                String path = "dead_pets." + ownerUuid.toString() + "." + i;
                
                config.set(path + ".name", deadInfo.getName());
                config.set(path + ".color", deadInfo.getColor());
                config.set(path + ".type", deadInfo.getType());
                config.set(path + ".is_public", deadInfo.isPublic());
                config.set(path + ".behavior", deadInfo.getBehavior());
                config.set(path + ".max_health", deadInfo.getMaxHealth());
                
                // Save death location
                Location deathLoc = deadInfo.getDeathLocation();
                config.set(path + ".world", deathLoc.getWorld().getName());
                config.set(path + ".x", deathLoc.getX());
                config.set(path + ".y", deathLoc.getY());
                config.set(path + ".z", deathLoc.getZ());
                
                // Save potion effects
                List<String> effects = new ArrayList<>();
                for (org.bukkit.potion.PotionEffect effect : deadInfo.getPotionEffects()) {
                    effects.add(effect.getType().getName() + ":" + effect.getDuration() + ":" + effect.getAmplifier());
                }
                if (!effects.isEmpty()) {
                    config.set(path + ".effects", effects);
                }
                
                // Save attributes
                List<String> attrList = new ArrayList<>();
                for (Map.Entry<org.bukkit.attribute.Attribute, Double> attrEntry : deadInfo.getAttributes().entrySet()) {
                    attrList.add(attrEntry.getKey().name() + ":" + attrEntry.getValue());
                }
                if (!attrList.isEmpty()) {
                    config.set(path + ".attributes", attrList);
                }
                
                config.set(path + ".invincible", deadInfo.isInvincible());
            }
        }
        
        try {
            config.save(dataFile);
            plugin.getLogger().info("Saved " + savedCount + " pets to data file.");
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save pets data!", e);
        }
    }

    /**
     * Load pet data from file
     */
    public void loadPets() {
        if (!dataFile.exists()) {
            plugin.getLogger().info("No pets data file found, starting fresh.");
            return;
        }
        
        FileConfiguration config = YamlConfiguration.loadConfiguration(dataFile);
        
        ConfigurationSection petsSection = config.getConfigurationSection("pets");
        if (petsSection != null) {
            int loadedCount = 0;
            int missingCount = 0;
            
            for (String petUuidStr : petsSection.getKeys(false)) {
                UUID petUuid;
                try {
                    petUuid = UUID.fromString(petUuidStr);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid pet UUID: " + petUuidStr);
                    continue;
                }
                
                UUID ownerUuid;
                try {
                    ownerUuid = UUID.fromString(petsSection.getString(petUuidStr + ".owner"));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid owner UUID for pet: " + petUuidStr);
                    continue;
                }
                
                // Check if the pet entity still exists
                LivingEntity pet = findPetEntity(petUuid);
                if (pet == null) {
                    // Pet entity doesn't exist, skip
                    missingCount++;
                    continue;
                }
                
                // Restore pet data
                String name = petsSection.getString(petUuidStr + ".name");
                String color = petsSection.getString(petUuidStr + ".color", "WHITE");
                String type = petsSection.getString(petUuidStr + ".type");
                boolean isPublic = petsSection.getBoolean(petUuidStr + ".is_public", false);
                String behavior = petsSection.getString(petUuidStr + ".behavior", "follow");
                
                // Restore to PetManager
                petManager.restorePetData(petUuid, ownerUuid, name, color, type, isPublic, behavior);
                
                // Restore attributes
                List<String> attrList = petsSection.getStringList(petUuidStr + ".attributes");
                for (String attrStr : attrList) {
                    String[] parts = attrStr.split(":");
                    if (parts.length == 2) {
                        try {
                            org.bukkit.attribute.Attribute attr = org.bukkit.attribute.Attribute.valueOf(parts[0]);
                            double value = Double.parseDouble(parts[1]);
                            petManager.setPetAttribute(pet, attr, value);
                        } catch (Exception e) {
                            plugin.getLogger().warning("Failed to restore attribute: " + attrStr);
                        }
                    }
                }
                
                // Restore special modes
                if (petsSection.getBoolean(petUuidStr + ".invincible", false)) {
                    petManager.setPetInvincible(pet, true);
                }
                if (petsSection.getBoolean(petUuidStr + ".truck", false)) {
                    double minSpeed = petsSection.getDouble(petUuidStr + ".truck_min_speed", 0.5);
                    boolean seckill = petsSection.getBoolean(petUuidStr + ".truck_seckill", false);
                    petManager.setPetTruck(pet, true, minSpeed, seckill);
                }
                if (petsSection.getBoolean(petUuidStr + ".rideable", false)) {
                    petManager.setPetRideable(pet, true);
                }
                
                // Restore potion effects
                List<String> effects = petsSection.getStringList(petUuidStr + ".effects");
                for (String effectStr : effects) {
                    String[] parts = effectStr.split(":");
                    if (parts.length == 3) {
                        try {
                            org.bukkit.potion.PotionEffectType effectType = org.bukkit.potion.PotionEffectType.getByName(parts[0]);
                            if (effectType != null) {
                                int duration = Integer.parseInt(parts[1]);
                                int amplifier = Integer.parseInt(parts[2]);
                                org.bukkit.potion.PotionEffect effect = new org.bukkit.potion.PotionEffect(
                                    effectType, duration, amplifier, false, false
                                );
                                pet.addPotionEffect(effect);
                            }
                        } catch (Exception e) {
                            plugin.getLogger().warning("Failed to restore effect: " + effectStr);
                        }
                    }
                }
                
                // Restore NBT data
                restoreNBTData(pet, ownerUuid, name, color, type, isPublic, behavior);
                
                loadedCount++;
            }
            
            plugin.getLogger().info("Loaded " + loadedCount + " pets from data file. (" + missingCount + " pets not found)");
        }
        
        // Load dead pets
        ConfigurationSection deadPetsSection = config.getConfigurationSection("dead_pets");
        if (deadPetsSection != null) {
            for (String ownerUuidStr : deadPetsSection.getKeys(false)) {
                UUID ownerUuid;
                try {
                    ownerUuid = UUID.fromString(ownerUuidStr);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                
                ConfigurationSection ownerSection = deadPetsSection.getConfigurationSection(ownerUuidStr);
                if (ownerSection != null) {
                    for (String indexStr : ownerSection.getKeys(false)) {
                        String path = ownerUuidStr + "." + indexStr;
                        
                        String name = config.getString("dead_pets." + path + ".name");
                        String color = config.getString("dead_pets." + path + ".color", "WHITE");
                        String type = config.getString("dead_pets." + path + ".type");
                        boolean isPublic = config.getBoolean("dead_pets." + path + ".is_public", false);
                        String behavior = config.getString("dead_pets." + path + ".behavior", "follow");
                        double maxHealth = config.getDouble("dead_pets." + path + ".max_health", 20.0);
                        boolean invincible = config.getBoolean("dead_pets." + path + ".invincible", false);
                        
                        // Restore death location
                        World world = plugin.getServer().getWorld(config.getString("dead_pets." + path + ".world"));
                        double x = config.getDouble("dead_pets." + path + ".x");
                        double y = config.getDouble("dead_pets." + path + ".y");
                        double z = config.getDouble("dead_pets." + path + ".z");
                        Location deathLoc = new Location(world, x, y, z);
                        
                        // Restore potion effects
                        List<org.bukkit.potion.PotionEffect> effects = new ArrayList<>();
                        List<String> effectStrs = config.getStringList("dead_pets." + path + ".effects");
                        for (String effectStr : effectStrs) {
                            String[] parts = effectStr.split(":");
                            if (parts.length == 3) {
                                try {
                                    org.bukkit.potion.PotionEffectType effectType = org.bukkit.potion.PotionEffectType.getByName(parts[0]);
                                    if (effectType != null) {
                                        int duration = Integer.parseInt(parts[1]);
                                        int amplifier = Integer.parseInt(parts[2]);
                                        effects.add(new org.bukkit.potion.PotionEffect(effectType, duration, amplifier, false, false));
                                    }
                                } catch (Exception e) {
                                    // Ignore
                                }
                            }
                        }
                        
                        // Restore attributes
                        Map<org.bukkit.attribute.Attribute, Double> attributes = new HashMap<>();
                        List<String> attrStrs = config.getStringList("dead_pets." + path + ".attributes");
                        for (String attrStr : attrStrs) {
                            String[] parts = attrStr.split(":");
                            if (parts.length == 2) {
                                try {
                                    org.bukkit.attribute.Attribute attr = org.bukkit.attribute.Attribute.valueOf(parts[0]);
                                    double value = Double.parseDouble(parts[1]);
                                    attributes.put(attr, value);
                                } catch (Exception e) {
                                    // Ignore
                                }
                            }
                        }
                        
                        PetManager.DeadPetInfo deadInfo = new PetManager.DeadPetInfo(
                            name, color, type, deathLoc, isPublic, behavior, maxHealth, effects, attributes, invincible
                        );
                        
                        petManager.restoreDeadPet(ownerUuid, deadInfo);
                    }
                }
            }
            
            plugin.getLogger().info("Loaded dead pets from data file.");
        }
    }

    /**
     * Find a pet entity by UUID
     */
    private LivingEntity findPetEntity(UUID petUuid) {
        for (World world : plugin.getServer().getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity.getUniqueId().equals(petUuid) && entity instanceof LivingEntity) {
                    return (LivingEntity) entity;
                }
            }
        }
        return null;
    }

    /**
     * Restore NBT data to a pet entity
     */
    private void restoreNBTData(LivingEntity pet, UUID ownerUuid, String name, String color, String type, boolean isPublic, String behavior) {
        PersistentDataContainer data = pet.getPersistentDataContainer();
        NamespacedKey ownerKey = new NamespacedKey(plugin, "pet_owner");
        NamespacedKey nameKey = new NamespacedKey(plugin, "pet_name");
        NamespacedKey colorKey = new NamespacedKey(plugin, "pet_color");
        NamespacedKey typeKey = new NamespacedKey(plugin, "pet_type");
        NamespacedKey publicKey = new NamespacedKey(plugin, "pet_public");
        NamespacedKey behaviorKey = new NamespacedKey(plugin, "pet_behavior");
        
        data.set(ownerKey, PersistentDataType.STRING, ownerUuid.toString());
        data.set(nameKey, PersistentDataType.STRING, name);
        data.set(colorKey, PersistentDataType.STRING, color);
        data.set(typeKey, PersistentDataType.STRING, type);
        data.set(publicKey, PersistentDataType.INTEGER, isPublic ? 1 : 0);
        data.set(behaviorKey, PersistentDataType.STRING, behavior);
        
        // Set custom name
        net.md_5.bungee.api.ChatColor bungeeColor = petManager.parseColor(color);
        org.bukkit.ChatColor bukkitColor = org.bukkit.ChatColor.valueOf(bungeeColor.name());
        String coloredName = bukkitColor + name;
        pet.setCustomName(coloredName);
        pet.setCustomNameVisible(true);
        pet.setPersistent(true);
    }
}