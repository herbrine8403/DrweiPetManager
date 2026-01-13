package com.petbinder.managers;

import com.petbinder.PetBinder;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

public class PetManager {

    private final PetBinder plugin;
    private final Map<UUID, UUID> petOwners; // Entity UUID -> Owner UUID
    private final Map<UUID, List<UUID>> ownerPets; // Owner UUID -> List of Entity UUIDs
    private final Map<UUID, PetInfo> petInfo; // Entity UUID -> PetInfo
    private final Map<UUID, List<DeadPetInfo>> deadPets; // Owner UUID -> List of DeadPetInfo
    private final Map<UUID, Map<org.bukkit.attribute.Attribute, Double>> petAttributes; // Entity UUID -> Attribute modifications
    private final Map<UUID, Boolean> petInvincible; // Entity UUID -> Invincible status
    private final Map<UUID, Boolean> petTruck; // Entity UUID -> Truck mode status
    private final Map<UUID, Boolean> petRideable; // Entity UUID -> Rideable status
    private final Map<UUID, Double> petTruckMinSpeed; // Entity UUID -> Truck minimum speed for collision damage
    private final Map<UUID, Double> petTruckDamage; // Entity UUID -> Truck collision damage
    private final Map<UUID, Boolean> petTruckSeckill; // Entity UUID -> Truck seckill mode (always 255 damage)
    private final Set<UUID> teleportingPets; // Pets currently being teleported by the plugin
    private final Map<UUID, Long> lastCollisionTime; // Entity UUID -> Last collision time (to prevent spam damage)

    public PetManager(PetBinder plugin) {
        this.plugin = plugin;
        this.petOwners = new HashMap<>();
        this.ownerPets = new HashMap<>();
        this.petInfo = new HashMap<>();
        this.deadPets = new HashMap<>();
        this.petAttributes = new HashMap<>();
        this.petInvincible = new HashMap<>();
        this.petTruck = new HashMap<>();
        this.petRideable = new HashMap<>();
        this.petTruckMinSpeed = new HashMap<>();
        this.petTruckDamage = new HashMap<>();
        this.petTruckSeckill = new HashMap<>();
        this.teleportingPets = new HashSet<>();
        this.lastCollisionTime = new HashMap<>();
    }

    /**
     * Binds a living entity to a player as a pet
     *
     * @param player The player who will own the pet
     * @param type The entity type to bind (null for nearest)
     * @param name The name for the pet
     * @param color The color code for the pet's name
     * @param distance Maximum distance to search for entity
     * @param isPublic Whether the pet is public (shared with team) or private
     * @return true if successful, false otherwise
     */
    public boolean bindPet(Player player, String type, String name, String color, double distance, boolean isPublic) {
        LivingEntity targetEntity;

        if (type == null || type.isEmpty() || type.equalsIgnoreCase("nearest")) {
            // Find the nearest living entity
            targetEntity = findNearestLivingEntity(player, distance);
        } else {
            // Find entity by type
            targetEntity = findEntityByType(player, type, distance);
        }

        if (targetEntity == null) {
            return false;
        }

        // Check if entity is already a pet
        if (isPet(targetEntity)) {
            return false;
        }

        // Check if entity is a player or armor stand
        if (targetEntity.getType() == EntityType.PLAYER ||
            targetEntity.getType() == EntityType.ARMOR_STAND) {
            return false;
        }

        // Get the ChatColor from the color string
        ChatColor chatColor = parseColor(color);
        String coloredName = chatColor + name;

        // Set the custom name
        targetEntity.setCustomName(coloredName);
        targetEntity.setCustomNameVisible(true);

        // Make the entity persistent to prevent it from being unloaded
        targetEntity.setPersistent(true);

        // Store pet data
        UUID entityUuid = targetEntity.getUniqueId();
        UUID playerUuid = player.getUniqueId();

        petOwners.put(entityUuid, playerUuid);
        
        // Add to owner's pet list
        ownerPets.computeIfAbsent(playerUuid, k -> new ArrayList<>()).add(entityUuid);

        // Create pet info
        PetInfo info = new PetInfo(name, color, type != null ? type : targetEntity.getType().name(), distance, isPublic, "follow");
        petInfo.put(entityUuid, info);

        // Store in persistent data
        PersistentDataContainer data = targetEntity.getPersistentDataContainer();
        NamespacedKey ownerKey = new NamespacedKey(plugin, "pet_owner");
        NamespacedKey nameKey = new NamespacedKey(plugin, "pet_name");
        NamespacedKey colorKey = new NamespacedKey(plugin, "pet_color");
        NamespacedKey typeKey = new NamespacedKey(plugin, "pet_type");
        NamespacedKey publicKey = new NamespacedKey(plugin, "pet_public");
        NamespacedKey behaviorKey = new NamespacedKey(plugin, "pet_behavior");
        data.set(ownerKey, PersistentDataType.STRING, playerUuid.toString());
        data.set(nameKey, PersistentDataType.STRING, name);
        data.set(colorKey, PersistentDataType.STRING, color);
        data.set(typeKey, PersistentDataType.STRING, type != null ? type : targetEntity.getType().name());
        data.set(publicKey, PersistentDataType.INTEGER, isPublic ? 1 : 0);
        data.set(behaviorKey, PersistentDataType.STRING, "follow");

        // Make the entity follow the player
        makePetFollowPlayer(targetEntity, player);

        return true;
    }

    /**
     * Finds the nearest living entity to the player
     */
    private LivingEntity findNearestLivingEntity(Player player, double maxDistance) {
        Location playerLoc = player.getLocation();
        LivingEntity nearest = null;
        double minDistance = maxDistance;

        for (Entity entity : player.getNearbyEntities(maxDistance, maxDistance, maxDistance)) {
            if (entity instanceof LivingEntity && entity != player) {
                double distance = playerLoc.distance(entity.getLocation());
                if (distance < minDistance) {
                    minDistance = distance;
                    nearest = (LivingEntity) entity;
                }
            }
        }

        return nearest;
    }

    /**
     * Finds an entity by type
     */
    private LivingEntity findEntityByType(Player player, String type, double maxDistance) {
        EntityType entityType;
        try {
            entityType = EntityType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }

        Location playerLoc = player.getLocation();
        LivingEntity target = null;
        double minDistance = maxDistance;

        for (Entity entity : player.getNearbyEntities(maxDistance, maxDistance, maxDistance)) {
            if (entity.getType() == entityType && entity instanceof LivingEntity && entity != player) {
                double distance = playerLoc.distance(entity.getLocation());
                if (distance < minDistance) {
                    minDistance = distance;
                    target = (LivingEntity) entity;
                }
            }
        }

        return target;
    }

    /**
     * Parses a color string to ChatColor
     */
    public ChatColor parseColor(String color) {
        if (color == null || color.isEmpty()) {
            return ChatColor.WHITE;
        }

        // Handle hex color codes like &#RRGGBB or #RRGGBB
        if (color.startsWith("&#") && color.length() == 9) {
            try {
                String hex = color.substring(2);
                return ChatColor.of("#" + hex);
            } catch (IllegalArgumentException e) {
                return ChatColor.WHITE;
            }
        }

        if (color.startsWith("#") && color.length() == 7) {
            try {
                return ChatColor.of(color);
            } catch (IllegalArgumentException e) {
                return ChatColor.WHITE;
            }
        }

        // Handle legacy color codes like &a, &c, etc.
        if (color.startsWith("&") && color.length() == 2) {
            char colorCode = color.charAt(1);
            ChatColor chatColor = ChatColor.getByChar(colorCode);
            if (chatColor != null) {
                return chatColor;
            }
        }

        // Handle named colors like RED, BLUE, etc.
        try {
            return ChatColor.valueOf(color.toUpperCase());
        } catch (IllegalArgumentException e) {
            return ChatColor.WHITE;
        }
    }

    /**
     * Makes the pet follow the player
     */
    private void makePetFollowPlayer(LivingEntity pet, Player player) {
        if (pet instanceof Tameable) {
            Tameable tameable = (Tameable) pet;
            tameable.setTamed(true);
            tameable.setOwner(player);
        }
    }

    /**
     * Checks if an entity is a pet
     */
    public boolean isPet(Entity entity) {
        // First check in-memory map (faster)
        if (petOwners.containsKey(entity.getUniqueId())) {
            return true;
        }

        // If not in memory, check NBT persistent data
        // This allows pets to be identified after being unloaded and reloaded
        if (entity instanceof LivingEntity) {
            LivingEntity living = (LivingEntity) entity;
            PersistentDataContainer data = living.getPersistentDataContainer();
            NamespacedKey ownerKey = new NamespacedKey(plugin, "pet_owner");
            String ownerUuid = data.get(ownerKey, PersistentDataType.STRING);
            if (ownerUuid != null) {
                // Found pet data in NBT, restore it to memory
                UUID petUuid = entity.getUniqueId();
                UUID playerUuid = UUID.fromString(ownerUuid);

                // Restore to in-memory maps
                petOwners.put(petUuid, playerUuid);

                // Only add to owner's pet list if not already there (prevent duplicates)
                List<UUID> pets = ownerPets.computeIfAbsent(playerUuid, k -> new ArrayList<>());
                if (!pets.contains(petUuid)) {
                    pets.add(petUuid);
                }

                // Restore pet info only if not already in memory
                if (!petInfo.containsKey(petUuid)) {
                    NamespacedKey nameKey = new NamespacedKey(plugin, "pet_name");
                    NamespacedKey colorKey = new NamespacedKey(plugin, "pet_color");
                    NamespacedKey typeKey = new NamespacedKey(plugin, "pet_type");
                    NamespacedKey publicKey = new NamespacedKey(plugin, "pet_public");
                    NamespacedKey behaviorKey = new NamespacedKey(plugin, "pet_behavior");

                    String name = data.get(nameKey, PersistentDataType.STRING);
                    String color = data.get(colorKey, PersistentDataType.STRING);
                    String type = data.get(typeKey, PersistentDataType.STRING);
                    Integer isPublic = data.get(publicKey, PersistentDataType.INTEGER);
                    String behavior = data.get(behaviorKey, PersistentDataType.STRING);

                    if (name != null && type != null) {
                        PetInfo info = new PetInfo(
                            name,
                            color != null ? color : "WHITE",
                            type,
                            10.0,
                            isPublic != null && isPublic == 1,
                            behavior != null ? behavior : "follow"
                        );
                        petInfo.put(petUuid, info);
                    }
                }

                return true;
            }
        }

        return false;
    }

    /**
     * Checks if a player has any pets
     */
    public boolean hasPet(Player player) {
        List<UUID> pets = ownerPets.get(player.getUniqueId());
        return pets != null && !pets.isEmpty();
    }

    /**
     * Gets the number of pets a player has
     */
    public int getPetCount(Player player) {
        List<UUID> pets = ownerPets.get(player.getUniqueId());
        return pets != null ? pets.size() : 0;
    }

    /**
     * Gets all of a player's pets
     */
    public List<LivingEntity> getPlayerPets(Player player) {
        List<UUID> petUuids = ownerPets.get(player.getUniqueId());
        if (petUuids == null || petUuids.isEmpty()) {
            return new ArrayList<>();
        }

        // Use HashSet for O(1) lookups
        Set<UUID> petUuidSet = new HashSet<>(petUuids);
        List<LivingEntity> pets = new ArrayList<>();

        for (World world : plugin.getServer().getWorlds()) {
            for (Entity entity : world.getEntities()) {
                // Only check LivingEntity and skip if not a pet
                if (!(entity instanceof LivingEntity)) {
                    continue;
                }

                // Check if entity is a pet (this will also restore from NBT if needed)
                if (!isPet(entity)) {
                    continue;
                }

                // Check if this pet belongs to the player
                UUID ownerUuid = petOwners.get(entity.getUniqueId());
                if (ownerUuid != null && ownerUuid.equals(player.getUniqueId())) {
                    pets.add((LivingEntity) entity);
                }
            }
        }

        return pets;
    }

    /**
     * Gets a specific pet by index
     */
    public LivingEntity getPlayerPet(Player player, int index) {
        List<LivingEntity> pets = getPlayerPets(player);
        if (index < 0 || index >= pets.size()) {
            return null;
        }
        return pets.get(index);
    }

    /**
     * Gets a player's pet by entity UUID
     */
    public LivingEntity getPlayerPetByUuid(Player player, UUID petUuid) {
        // Check if the pet belongs to the player
        UUID ownerUuid = petOwners.get(petUuid);
        if (ownerUuid == null || !ownerUuid.equals(player.getUniqueId())) {
            return null;
        }

        // Find the pet in loaded worlds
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
     * Gets the owner of a pet
     */
    public UUID getPetOwner(Entity entity) {
        return petOwners.get(entity.getUniqueId());
    }

    /**
     * Gets pet info
     */
    public PetInfo getPetInfo(LivingEntity pet) {
        return petInfo.get(pet.getUniqueId());
    }

    /**
     * Sets pet behavior
     */
    public void setPetBehavior(LivingEntity pet, String behavior) {
        PetInfo info = petInfo.get(pet.getUniqueId());
        if (info != null) {
            info.setBehavior(behavior);

            // Update persistent data
            PersistentDataContainer data = pet.getPersistentDataContainer();
            NamespacedKey behaviorKey = new NamespacedKey(plugin, "pet_behavior");
            data.set(behaviorKey, PersistentDataType.STRING, behavior);
        }
    }

    /**
     * Gets pet behavior
     */
    public String getPetBehavior(LivingEntity pet) {
        PetInfo info = petInfo.get(pet.getUniqueId());
        if (info != null) {
            return info.getBehavior();
        }
        return "follow";
    }

    /**
     * Checks if a pet is public
     */
    public boolean isPetPublic(LivingEntity pet) {
        PetInfo info = petInfo.get(pet.getUniqueId());
        if (info != null) {
            return info.isPublic();
        }
        return false;
    }

    /**
     * Removes a pet
     */
    public void removePet(Entity entity) {
        UUID entityUuid = entity.getUniqueId();
        UUID ownerUuid = petOwners.remove(entityUuid);

        if (ownerUuid != null) {
            List<UUID> pets = ownerPets.get(ownerUuid);
            if (pets != null) {
                pets.remove(entityUuid);
                if (pets.isEmpty()) {
                    ownerPets.remove(ownerUuid);
                }
            }
        }

        petInfo.remove(entityUuid);

        // Remove from team if any
        if (plugin.getTeamManager() != null && plugin.getTeamManager().isPetInTeam((LivingEntity) entity)) {
            TeamManager.PetTeam team = plugin.getTeamManager().getPetTeam((LivingEntity) entity);
            if (team != null) {
                plugin.getTeamManager().removePetFromTeam(team.getName(), (LivingEntity) entity);
            }
        }

        if (entity instanceof LivingEntity) {
            PersistentDataContainer data = ((LivingEntity) entity).getPersistentDataContainer();
            NamespacedKey ownerKey = new NamespacedKey(plugin, "pet_owner");
            NamespacedKey nameKey = new NamespacedKey(plugin, "pet_name");
            NamespacedKey colorKey = new NamespacedKey(plugin, "pet_color");
            NamespacedKey typeKey = new NamespacedKey(plugin, "pet_type");
            NamespacedKey publicKey = new NamespacedKey(plugin, "pet_public");
            NamespacedKey behaviorKey = new NamespacedKey(plugin, "pet_behavior");
            data.remove(ownerKey);
            data.remove(nameKey);
            data.remove(colorKey);
            data.remove(typeKey);
            data.remove(publicKey);
            data.remove(behaviorKey);

            if (entity instanceof Tameable) {
                Tameable tameable = (Tameable) entity;
                tameable.setTamed(false);
                tameable.setOwner(null);
            }
        }
    }

    /**
     * Removes all pets
     */
    public void removeAllPets() {
        for (UUID petUuid : petOwners.keySet()) {
            for (World world : plugin.getServer().getWorlds()) {
                for (Entity entity : world.getEntities()) {
                    if (entity.getUniqueId().equals(petUuid)) {
                        removePet(entity);
                        break;
                    }
                }
            }
        }

        petOwners.clear();
        ownerPets.clear();
        petInfo.clear();
    }

    public Map<UUID, UUID> getPetOwners() {
        return petOwners;
    }

    public Map<UUID, List<UUID>> getOwnerPets() {
        return ownerPets;
    }

    /**
     * Pet info class
     */
    public static class PetInfo {
        private String name;
        private String color;
        private String type;
        private double distance;
        private boolean isPublic;
        private String behavior;

        public PetInfo(String name, String color, String type, double distance, boolean isPublic, String behavior) {
            this.name = name;
            this.color = color;
            this.type = type;
            this.distance = distance;
            this.isPublic = isPublic;
            this.behavior = behavior;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getColor() {
            return color;
        }

        public void setColor(String color) {
            this.color = color;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public double getDistance() {
            return distance;
        }

        public void setDistance(double distance) {
            this.distance = distance;
        }

        public boolean isPublic() {
            return isPublic;
        }

        public void setPublic(boolean isPublic) {
            this.isPublic = isPublic;
        }

        public String getBehavior() {
            return behavior;
        }

        public void setBehavior(String behavior) {
            this.behavior = behavior;
        }
    }

    /**
     * Dead pet info class for respawning
     */
    public static class DeadPetInfo {
        private final String name;
        private final String color;
        private final String type;
        private final Location deathLocation;
        private final boolean isPublic;
        private final String behavior;
        private final double maxHealth;
        private final List<org.bukkit.potion.PotionEffect> potionEffects;
        private final Map<org.bukkit.attribute.Attribute, Double> attributes;
        private final boolean invincible;

        public DeadPetInfo(String name, String color, String type, Location deathLocation, boolean isPublic, String behavior, double maxHealth, List<org.bukkit.potion.PotionEffect> potionEffects, Map<org.bukkit.attribute.Attribute, Double> attributes, boolean invincible) {
            this.name = name;
            this.color = color;
            this.type = type;
            this.deathLocation = deathLocation;
            this.isPublic = isPublic;
            this.behavior = behavior;
            this.maxHealth = maxHealth;
            this.potionEffects = potionEffects;
            this.attributes = attributes;
            this.invincible = invincible;
        }

        public String getName() {
            return name;
        }

        public String getColor() {
            return color;
        }

        public String getType() {
            return type;
        }

        public Location getDeathLocation() {
            return deathLocation;
        }

        public boolean isPublic() {
            return isPublic;
        }

        public String getBehavior() {
            return behavior;
        }

        public double getMaxHealth() {
            return maxHealth;
        }

        public List<org.bukkit.potion.PotionEffect> getPotionEffects() {
            return potionEffects;
        }

        public Map<org.bukkit.attribute.Attribute, Double> getAttributes() {
            return attributes;
        }

        public boolean isInvincible() {
            return invincible;
        }
    }

    /**
     * Save dead pet info for respawning
     */
    public void saveDeadPet(Player player, LivingEntity pet) {
        UUID playerUuid = player.getUniqueId();
        PetInfo info = petInfo.get(pet.getUniqueId());

        if (info != null) {
            // Save all active potion effects
            List<org.bukkit.potion.PotionEffect> effects = new ArrayList<>();
            for (org.bukkit.potion.PotionEffect effect : pet.getActivePotionEffects()) {
                effects.add(new org.bukkit.potion.PotionEffect(
                    effect.getType(),
                    effect.getDuration(),
                    effect.getAmplifier(),
                    effect.isAmbient(),
                    effect.hasParticles(),
                    effect.hasIcon()
                ));
            }

            // Save modified attributes
            Map<org.bukkit.attribute.Attribute, Double> attributes = new HashMap<>();
            Map<org.bukkit.attribute.Attribute, Double> petAttrs = petAttributes.get(pet.getUniqueId());
            if (petAttrs != null) {
                attributes.putAll(petAttrs);
            }

            // Save invincible status
            boolean invincible = isPetInvincible(pet);

            DeadPetInfo deadInfo = new DeadPetInfo(
                info.getName(),
                info.getColor(),
                info.getType(),
                pet.getLocation(),
                info.isPublic(),
                info.getBehavior(),
                pet.getMaxHealth(),
                effects,
                attributes,
                invincible
            );

            deadPets.computeIfAbsent(playerUuid, k -> new ArrayList<DeadPetInfo>()).add(deadInfo);
        }
    }

    /**
     * Get all dead pets for a player
     */
    public List<DeadPetInfo> getDeadPets(Player player) {
        List<DeadPetInfo> pets = deadPets.get(player.getUniqueId());
        return pets != null ? new ArrayList<>(pets) : new ArrayList<DeadPetInfo>();
    }

    /**
     * Get dead pet count for a player
     */
    public int getDeadPetCount(Player player) {
        List<DeadPetInfo> pets = deadPets.get(player.getUniqueId());
        return pets != null ? pets.size() : 0;
    }

    /**
     * Respawn a dead pet
     */
    public LivingEntity respawnPet(Player player, int index) {
        List<DeadPetInfo> deadPetList = deadPets.get(player.getUniqueId());
        if (deadPetList == null || index < 0 || index >= deadPetList.size()) {
            return null;
        }

        DeadPetInfo deadInfo = deadPetList.get(index);

        try {
            EntityType entityType = EntityType.valueOf(deadInfo.getType().toUpperCase());
            LivingEntity newPet = (LivingEntity) player.getWorld().spawnEntity(player.getLocation(), entityType);

            // Restore pet properties
            ChatColor chatColor = parseColor(deadInfo.getColor());
            String coloredName = chatColor + deadInfo.getName();
            newPet.setCustomName(coloredName);
            newPet.setCustomNameVisible(true);
            newPet.setMaxHealth(deadInfo.getMaxHealth());
            newPet.setHealth(deadInfo.getMaxHealth());

            // Restore potion effects
            for (org.bukkit.potion.PotionEffect effect : deadInfo.getPotionEffects()) {
                newPet.addPotionEffect(effect);
            }

            // Restore attributes
            for (Map.Entry<org.bukkit.attribute.Attribute, Double> entry : deadInfo.getAttributes().entrySet()) {
                petAttributes.computeIfAbsent(newPet.getUniqueId(), k -> new HashMap<>()).put(entry.getKey(), entry.getValue());
                if (newPet.getAttribute(entry.getKey()) != null) {
                    newPet.getAttribute(entry.getKey()).setBaseValue(entry.getValue());
                }
            }

            // Restore invincible status
            if (deadInfo.isInvincible()) {
                setPetInvincible(newPet, true);
            }

            // Re-bind to player
            UUID entityUuid = newPet.getUniqueId();
            UUID playerUuid = player.getUniqueId();

            petOwners.put(entityUuid, playerUuid);
            ownerPets.computeIfAbsent(playerUuid, k -> new ArrayList<>()).add(entityUuid);

            // Create pet info
            PetInfo info = new PetInfo(
                deadInfo.getName(),
                deadInfo.getColor(),
                deadInfo.getType(),
                10.0,
                deadInfo.isPublic(),
                deadInfo.getBehavior()
            );
            petInfo.put(entityUuid, info);

            // Store in persistent data
            PersistentDataContainer data = newPet.getPersistentDataContainer();
            NamespacedKey ownerKey = new NamespacedKey(plugin, "pet_owner");
            NamespacedKey nameKey = new NamespacedKey(plugin, "pet_name");
            NamespacedKey colorKey = new NamespacedKey(plugin, "pet_color");
            NamespacedKey typeKey = new NamespacedKey(plugin, "pet_type");
            NamespacedKey publicKey = new NamespacedKey(plugin, "pet_public");
            NamespacedKey behaviorKey = new NamespacedKey(plugin, "pet_behavior");
            data.set(ownerKey, PersistentDataType.STRING, playerUuid.toString());
            data.set(nameKey, PersistentDataType.STRING, deadInfo.getName());
            data.set(colorKey, PersistentDataType.STRING, deadInfo.getColor());
            data.set(typeKey, PersistentDataType.STRING, deadInfo.getType());
            data.set(publicKey, PersistentDataType.INTEGER, deadInfo.isPublic() ? 1 : 0);
            data.set(behaviorKey, PersistentDataType.STRING, deadInfo.getBehavior());

            // Make the pet follow the player
            makePetFollowPlayer(newPet, player);

            // Remove from dead pets list
            deadPetList.remove(index);
            if (deadPetList.isEmpty()) {
                deadPets.remove(playerUuid);
            }

            return newPet;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Clear all dead pets for a player
     */
    public void clearDeadPets(Player player) {
        deadPets.remove(player.getUniqueId());
    }

    /**
     * Set pet attribute value
     */
    public void setPetAttribute(LivingEntity pet, org.bukkit.attribute.Attribute attribute, double value) {
        UUID petUuid = pet.getUniqueId();
        petAttributes.computeIfAbsent(petUuid, k -> new HashMap<>()).put(attribute, value);

        // Apply to the entity
        if (pet.getAttribute(attribute) != null) {
            pet.getAttribute(attribute).setBaseValue(value);
        }
    }

    /**
     * Get pet attribute value
     */
    public Double getPetAttribute(LivingEntity pet, org.bukkit.attribute.Attribute attribute) {
        UUID petUuid = pet.getUniqueId();
        Map<org.bukkit.attribute.Attribute, Double> attributes = petAttributes.get(petUuid);
        if (attributes != null && attributes.containsKey(attribute)) {
            return attributes.get(attribute);
        }
        return null;
    }

    /**
     * Reset pet attribute to default
     */
    public void resetPetAttribute(LivingEntity pet, org.bukkit.attribute.Attribute attribute) {
        UUID petUuid = pet.getUniqueId();
        Map<org.bukkit.attribute.Attribute, Double> attributes = petAttributes.get(petUuid);
        if (attributes != null) {
            attributes.remove(attribute);
        }

        // Reset to default
        if (pet.getAttribute(attribute) != null) {
            pet.getAttribute(attribute).setBaseValue(pet.getAttribute(attribute).getDefaultValue());
        }
    }

    /**
     * Get all modified attributes for a pet
     */
    public Map<org.bukkit.attribute.Attribute, Double> getPetAttributes(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        Map<org.bukkit.attribute.Attribute, Double> attributes = petAttributes.get(petUuid);
        return attributes != null ? new HashMap<>(attributes) : new HashMap<>();
    }

    /**
     * Set pet invincible status
     */
    public void setPetInvincible(LivingEntity pet, boolean invincible) {
        UUID petUuid = pet.getUniqueId();
        petInvincible.put(petUuid, invincible);
    }

    /**
     * Get pet invincible status
     */
    public boolean isPetInvincible(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        Boolean invincible = petInvincible.get(petUuid);
        return invincible != null && invincible;
    }

    /**
     * Apply invincible buffs (all positive effects at max level)
     */
    public void applyInvincibleBuffs(LivingEntity pet) {
        // Apply all positive potion effects at level 255
        org.bukkit.potion.PotionEffectType[] positiveEffects = {
            org.bukkit.potion.PotionEffectType.SPEED,
            org.bukkit.potion.PotionEffectType.STRENGTH,
            org.bukkit.potion.PotionEffectType.RESISTANCE,
            org.bukkit.potion.PotionEffectType.REGENERATION,
            org.bukkit.potion.PotionEffectType.HASTE,
            org.bukkit.potion.PotionEffectType.HEALTH_BOOST,
            org.bukkit.potion.PotionEffectType.ABSORPTION,
            org.bukkit.potion.PotionEffectType.JUMP_BOOST,
            org.bukkit.potion.PotionEffectType.NIGHT_VISION,
            org.bukkit.potion.PotionEffectType.WATER_BREATHING,
            org.bukkit.potion.PotionEffectType.SATURATION,
            org.bukkit.potion.PotionEffectType.LUCK
        };

        for (org.bukkit.potion.PotionEffectType effectType : positiveEffects) {
            if (effectType != null) {
                // Duration: 999999 ticks (about 13.8 hours)
                // Amplifier: 255 (max level)
                org.bukkit.potion.PotionEffect effect = new org.bukkit.potion.PotionEffect(
                    effectType,
                    999999,
                    254, // 255 would be too high for some effects
                    false,
                    false
                );
                pet.addPotionEffect(effect);
            }
        }

        // Set max health to very high
        if (pet.getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH) != null) {
            pet.getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).setBaseValue(2048.0);
        }

        // Set health to max
        pet.setHealth(2048.0);
    }

    /**
     * Remove pet attributes and invincible status
     */
    public void removePetAttributes(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        petAttributes.remove(petUuid);
        petInvincible.remove(petUuid);

        // Reset all attributes to default
        for (org.bukkit.attribute.Attribute attribute : org.bukkit.attribute.Attribute.values()) {
            if (pet.getAttribute(attribute) != null) {
                pet.getAttribute(attribute).setBaseValue(pet.getAttribute(attribute).getDefaultValue());
            }
        }
    }

    /**
     * Mark a pet as being teleported by the plugin
     */
    public void markPetTeleporting(LivingEntity pet) {
        teleportingPets.add(pet.getUniqueId());
    }

    /**
     * Unmark a pet as being teleported
     */
    public void unmarkPetTeleporting(LivingEntity pet) {
        teleportingPets.remove(pet.getUniqueId());
    }

    /**
     * Check if a pet is being teleported by the plugin
     */
    public boolean isPetTeleporting(LivingEntity pet) {
        return teleportingPets.contains(pet.getUniqueId());
    }

    /**
     * Set pet TRUCK mode status
     */
    public void setPetTruck(LivingEntity pet, boolean truck, double minSpeed, boolean seckill) {
        UUID petUuid = pet.getUniqueId();
        petTruck.put(petUuid, truck);
        petTruckMinSpeed.put(petUuid, minSpeed);
        if (truck) {
            petTruckSeckill.put(petUuid, seckill);
        } else {
            petTruckSeckill.remove(petUuid);
        }
    }

    /**
     * Set pet TRUCK mode status (without seckill)
     */
    public void setPetTruck(LivingEntity pet, boolean truck, double minSpeed) {
        setPetTruck(pet, truck, minSpeed, false);
    }

    /**
     * Get pet TRUCK mode status
     */
    public boolean isPetTruck(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        return petTruck.containsKey(petUuid) && petTruck.get(petUuid);
    }

    /**
     * Get pet TRUCK minimum speed
     */
    public double getPetTruckMinSpeed(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        return petTruckMinSpeed.getOrDefault(petUuid, 0.5);
    }

    /**
     * Get pet TRUCK seckill status
     */
    public boolean isPetTruckSeckill(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        return petTruckSeckill.containsKey(petUuid) && petTruckSeckill.get(petUuid);
    }

    /**
     * Set pet TRUCK seckill status
     */
    public void setPetTruckSeckill(LivingEntity pet, boolean seckill) {
        UUID petUuid = pet.getUniqueId();
        if (seckill) {
            petTruckSeckill.put(petUuid, true);
        } else {
            petTruckSeckill.remove(petUuid);
        }
    }

    /**
     * Calculate TRUCK collision damage based on current speed
     * Damage is a linear function: damage = (speed - 2) * (255 / 20), max 255 at 22 blocks/second
     * No damage when speed <= 2 blocks/second
     * If seckill mode is enabled, always returns 255 damage
     */
    public double calculateTruckDamage(LivingEntity pet, double currentSpeed) {
        // If seckill mode is enabled, always return 255 damage
        if (isPetTruckSeckill(pet)) {
            return 255.0;
        }

        double minSpeed = getPetTruckMinSpeed(pet);

        if (currentSpeed < minSpeed) {
            return 0;
        }

        // Damage is a linear function with much higher slope
        // Speed 2 = Damage 0
        // Speed 22 = Damage 255
        // Formula: damage = (speed - 2) * (255 / 20)
        double damage = (currentSpeed - 2.0) * (255.0 / 20.0);

        // No damage if speed <= 2
        if (damage < 0) {
            return 0;
        }

        // Cap at 255
        return Math.min(damage, 255.0);
    }

    /**
     * Set pet RIDEABLE mode status
     */
    public void setPetRideable(LivingEntity pet, boolean rideable) {
        UUID petUuid = pet.getUniqueId();
        petRideable.put(petUuid, rideable);

        if (rideable) {
            // Make the entity rideable
            if (pet instanceof Vehicle) {
                // Already a vehicle, just enable it
            } else {
                // For non-vehicle entities, we need to handle this differently
                // The passenger will be set when the player tries to ride
            }
        } else {
            // Remove any passengers
            if (pet.getPassengers() != null && !pet.getPassengers().isEmpty()) {
                for (Entity passenger : pet.getPassengers()) {
                    pet.removePassenger(passenger);
                }
            }
        }
    }

    /**
     * Get pet RIDEABLE mode status
     */
    public boolean isPetRideable(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        return petRideable.containsKey(petUuid) && petRideable.get(petUuid);
    }

    /**
     * Check if a pet can collide (TRUCK mode cooldown)
     */
    public boolean canPetCollide(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        long lastTime = lastCollisionTime.getOrDefault(petUuid, 0L);
        long currentTime = System.currentTimeMillis();
        // 20ms cooldown between collisions
        return (currentTime - lastTime) >= 20;
    }

    /**
     * Record pet collision time
     */
    public void recordPetCollision(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        lastCollisionTime.put(petUuid, System.currentTimeMillis());
    }

    /**
     * Remove pet TRUCK and RIDEABLE attributes
     */
    public void removePetSpecialAttributes(LivingEntity pet) {
        UUID petUuid = pet.getUniqueId();
        petTruck.remove(petUuid);
        petRideable.remove(petUuid);
        petTruckMinSpeed.remove(petUuid);
        petTruckDamage.remove(petUuid);
        petTruckSeckill.remove(petUuid);
        lastCollisionTime.remove(petUuid);
    }

    /**
     * Restore pet data from file storage
     * Used by DataManager to restore pets after server restart
     */
    public void restorePetData(UUID petUuid, UUID ownerUuid, String name, String color, String type, boolean isPublic, String behavior) {
        petOwners.put(petUuid, ownerUuid);
        ownerPets.computeIfAbsent(ownerUuid, k -> new ArrayList<>()).add(petUuid);
        
        PetInfo info = new PetInfo(name, color, type, 10.0, isPublic, behavior);
        petInfo.put(petUuid, info);
    }

    /**
     * Restore dead pet data from file storage
     * Used by DataManager to restore dead pets after server restart
     */
    public void restoreDeadPet(UUID ownerUuid, DeadPetInfo deadInfo) {
        deadPets.computeIfAbsent(ownerUuid, k -> new ArrayList<DeadPetInfo>()).add(deadInfo);
    }

    /**
     * Get all dead pets for all players
     * Used by DataManager to save all dead pets
     */
    public Map<UUID, List<DeadPetInfo>> getAllDeadPets() {
        return new HashMap<>(deadPets);
    }
}