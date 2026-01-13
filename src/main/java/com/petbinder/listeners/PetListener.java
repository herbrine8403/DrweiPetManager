package com.petbinder.listeners;

import com.petbinder.PetBinder;
import com.petbinder.managers.PetManager;
import com.petbinder.managers.TeamManager;
import org.bukkit.ChatColor;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class PetListener implements Listener {

    private final PetBinder plugin;
    private final PetManager petManager;
    private final TeamManager teamManager;
    private final Map<UUID, org.bukkit.util.Vector> lastPlayerMovement;
    private int taskId;

    public PetListener(PetBinder plugin) {
        this.plugin = plugin;
        this.petManager = plugin.getPetManager();
        this.teamManager = plugin.getTeamManager();
        this.lastPlayerMovement = new HashMap<>();
        this.taskId = -1;
        startMovementTask();
    }

    /**
     * Start the movement task to continuously update pet positions
     */
    private void startMovementTask() {
        taskId = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                if (player.getVehicle() == null) {
                    continue;
                }

                Entity vehicle = player.getVehicle();

                // Check if vehicle is a pet
                if (!petManager.isPet(vehicle) || !(vehicle instanceof LivingEntity)) {
                    continue;
                }

                LivingEntity pet = (LivingEntity) vehicle;

                // Check if RIDEABLE mode is enabled
                if (!petManager.isPetRideable(pet)) {
                    continue;
                }

                updatePetMovement(player, pet);
            }
        }, 0L, 1L).getTaskId();
    }

    /**
     * Update pet movement based on player input
     */
    private void updatePetMovement(Player player, LivingEntity pet) {
        // Get player's movement direction
        org.bukkit.util.Vector direction = player.getLocation().getDirection();
        direction.setY(0); // Keep horizontal movement separate
        direction.normalize();

        // Use pet's original movement speed attribute directly
        double speed = 0.1; // Default base speed
        if (pet.getAttribute(org.bukkit.attribute.Attribute.GENERIC_MOVEMENT_SPEED) != null) {
            speed = pet.getAttribute(org.bukkit.attribute.Attribute.GENERIC_MOVEMENT_SPEED).getValue();
        }

        // Check if pet can fly
        boolean canFly = false;
        if (pet instanceof org.bukkit.entity.Flying) {
            canFly = true;
        } else if (pet.getType() == org.bukkit.entity.EntityType.ENDER_DRAGON ||
                   pet.getType() == org.bukkit.entity.EntityType.WITHER) {
            canFly = true;
        }

        // Calculate new velocity
        org.bukkit.util.Vector velocity = new org.bukkit.util.Vector(0, 0, 0);

        // Get player's input
        org.bukkit.util.Vector playerVelocity = player.getVelocity();

        // Check if player is pressing movement keys
        boolean isMoving = Math.abs(playerVelocity.getX()) > 0.01 || Math.abs(playerVelocity.getZ()) > 0.01;

        if (isMoving) {
            // Use player's velocity direction with pet's original speed
            velocity.setX(playerVelocity.getX() * speed * 10.0);
            velocity.setZ(playerVelocity.getZ() * speed * 10.0);

            // Auto-jump for non-flying pets
            if (!canFly && pet.isOnGround()) {
                // Check if there's a block in front
                org.bukkit.Location checkLoc = pet.getLocation().clone().add(direction);
                if (checkLoc.getBlock().getType().isSolid()) {
                    // Check if we can jump over it
                    org.bukkit.Location aboveLoc = checkLoc.clone().add(0, 1, 0);
                    if (!aboveLoc.getBlock().getType().isSolid()) {
                        // Auto-jump
                        velocity.setY(0.42); // Standard jump height
                    }
                }
            }
        }

        // Vertical movement
        if (canFly) {
            // Elytra-like controls: pitch controls vertical movement when moving forward
            float pitch = player.getLocation().getPitch();
            boolean isMovingForward = isMoving;

            if (isMovingForward) {
                // Pitch controls vertical movement when moving forward
                // Looking up (negative pitch) = fly up
                // Looking down (positive pitch) = fly down
                // Use a smaller coefficient to reduce sensitivity
                double pitchRadians = Math.toRadians(pitch);
                double verticalMovement = -Math.sin(pitchRadians) * speed * 2.0;
                // Limit vertical movement to reasonable values
                verticalMovement = Math.max(-0.5, Math.min(0.5, verticalMovement));
                velocity.setY(verticalMovement);
            } else {
                // When not moving forward, apply slight gravity to slowly descend
                velocity.setY(-0.05);
            }
        } else {
            // For non-flying pets
            if (!pet.isOnGround()) {
                // Apply gravity when in the air
                velocity.setY(-0.5); // Gravity
            }
        }

        // Apply velocity to pet
        pet.setVelocity(velocity);

        // Make pet face the same direction as player
        pet.setRotation(player.getLocation().getYaw(), player.getLocation().getPitch());
    }

    /**
     * Stop the movement task
     */
    public void stopMovementTask() {
        if (taskId != -1) {
            plugin.getServer().getScheduler().cancelTask(taskId);
            taskId = -1;
        }
    }

    /**
     * Prevent pets from being damaged by their owners
     */
    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getDamager();
        Entity entity = event.getEntity();

        // Check if entity is a pet
        if (petManager.isPet(entity)) {
            UUID ownerUuid = petManager.getPetOwner(entity);
            
            // If the damager is the owner, cancel the damage
            if (ownerUuid != null && ownerUuid.equals(player.getUniqueId())) {
                event.setCancelled(true);
                player.sendMessage(ChatColor.YELLOW + plugin.getConfigManager().getColoredMessage("cannot_damage_pet"));
            }
            
            // If the damager is in the same team as the owner, cancel the damage
            if (ownerUuid != null) {
                TeamManager.PetTeam ownerTeam = teamManager.getPlayerTeam(ownerUuid);
                if (ownerTeam != null && ownerTeam.hasMember(player.getUniqueId())) {
                    event.setCancelled(true);
                    player.sendMessage(ChatColor.YELLOW + plugin.getConfigManager().getColoredMessage("cannot_damage_team_pet"));
                }
            }
        }

        // Check if player is attacking their own pet
        if (petManager.hasPet(player)) {
            List<LivingEntity> pets = petManager.getPlayerPets(player);
            for (LivingEntity pet : pets) {
                if (pet.equals(entity)) {
                    event.setCancelled(true);
                    player.sendMessage(ChatColor.YELLOW + plugin.getConfigManager().getColoredMessage("cannot_damage_pet"));
                    break;
                }
            }
        }
    }

    /**
     * Prevent pets from attacking their owners or team members
     */
    @EventHandler
    public void onEntityTargetLivingEntity(EntityTargetLivingEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity)) {
            return;
        }

        LivingEntity pet = (LivingEntity) event.getEntity();

        // Check if this is a pet
        if (!petManager.isPet(pet)) {
            return;
        }

        // Get the target
        LivingEntity target = event.getTarget();
        if (!(target instanceof Player)) {
            return;
        }

        Player targetPlayer = (Player) target;
        UUID ownerUuid = petManager.getPetOwner(pet);

        // If target is the owner, cancel
        if (ownerUuid != null && ownerUuid.equals(targetPlayer.getUniqueId())) {
            event.setCancelled(true);
            return;
        }

        // If target is in the same team as the owner, cancel
        if (ownerUuid != null) {
            TeamManager.PetTeam ownerTeam = teamManager.getPlayerTeam(ownerUuid);
            if (ownerTeam != null && ownerTeam.hasMember(targetPlayer.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    /**
     * Handle pet death
     */
    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();

        if (petManager.isPet(entity)) {
            UUID ownerUuid = petManager.getPetOwner(entity);

            if (ownerUuid != null) {
                Player owner = plugin.getServer().getPlayer(ownerUuid);
                if (owner != null && owner.isOnline()) {
                    // Save dead pet info for respawning
                    petManager.saveDeadPet(owner, entity);
                    owner.sendMessage(ChatColor.RED + plugin.getConfigManager().getColoredMessage("pet_died"));
                }
            }

            // Remove pet from manager
            petManager.removePet(entity);
        }
    }

    /**
     * Teleport all pets when owner teleports
     */
    @EventHandler
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();

        if (!petManager.hasPet(player)) {
            return;
        }

        List<LivingEntity> pets = petManager.getPlayerPets(player);
        for (LivingEntity pet : pets) {
            if (pet != null) {
                // Teleport pet to new location, even if in different world
                pet.teleport(event.getTo());
            }
        }
    }

    /**
     * Handle player quit - keep pets but notify
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        if (!petManager.hasPet(player)) {
            return;
        }

        // Pets will stay in the world but won't follow
        // The player can manage them when they come back
    }

    /**
     * Handle entity unload - pets are identified via NBT data and will be automatically restored when reloaded
     */
    @EventHandler
    public void onEntityUnload(org.bukkit.event.world.EntitiesUnloadEvent event) {
        // Pets are now identified via NBT persistent data
        // When they are reloaded, isPet() will read the NBT data and restore them to memory
        // No action needed here
    }

    /**
     * Prevent pets from teleporting away (like endermen)
     * But allow plugin-controlled teleports
     */
    @EventHandler
    public void onEntityTeleport(EntityTeleportEvent event) {
        Entity entity = event.getEntity();

        if (petManager.isPet(entity) && entity instanceof LivingEntity) {
            LivingEntity pet = (LivingEntity) entity;
            // Allow teleport if it's controlled by the plugin
            if (!petManager.isPetTeleporting(pet)) {
                event.setCancelled(true);
            }
        }
    }

    /**
     * Handle right-click on pet for RIDEABLE mode
     */
    @EventHandler
    public void onPlayerInteractEntity(org.bukkit.event.player.PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();

        // Check if the entity is a pet
        if (!petManager.isPet(entity) || !(entity instanceof LivingEntity)) {
            return;
        }

        LivingEntity pet = (LivingEntity) entity;

        // Check if RIDEABLE mode is enabled
        if (!petManager.isPetRideable(pet)) {
            return;
        }

        Player player = event.getPlayer();

        // Check if player can manage this pet
        UUID ownerUuid = petManager.getPetOwner(pet);
        if (ownerUuid != null && !ownerUuid.equals(player.getUniqueId())) {
            // Check if player is in the same team
            TeamManager.PetTeam ownerTeam = teamManager.getPlayerTeam(ownerUuid);
            if (ownerTeam == null || !ownerTeam.hasMember(player.getUniqueId())) {
                return;
            }
        }

        // Add player as passenger
        if (!pet.getPassengers().contains(player)) {
            pet.addPassenger(player);
            event.setCancelled(true);
            player.sendMessage(ChatColor.GREEN + "You are now riding " + ChatColor.YELLOW + pet.getCustomName() + ChatColor.GREEN + "!");
        }
    }

    /**
     * Handle TRUCK collision detection when player is riding
     */
    @EventHandler
    public void onPlayerMove(org.bukkit.event.player.PlayerMoveEvent event) {
        Player player = event.getPlayer();

        // Check if player is riding a pet
        if (player.getVehicle() == null) {
            return;
        }

        Entity vehicle = player.getVehicle();

        // Check if vehicle is a pet
        if (!petManager.isPet(vehicle) || !(vehicle instanceof LivingEntity)) {
            return;
        }

        LivingEntity pet = (LivingEntity) vehicle;

        // Handle TRUCK collision detection
        if (petManager.isPetTruck(pet)) {
            // Check cooldown
            if (petManager.canPetCollide(pet)) {
                // Calculate movement distance
                double distance = event.getFrom().distance(event.getTo());
                double minSpeed = petManager.getPetTruckMinSpeed(pet);

                // Check if speed is sufficient
                if (distance >= minSpeed) {
                    // Check for collisions with nearby entities
                    double collisionRadius = 1.0;
                    for (Entity nearby : pet.getNearbyEntities(collisionRadius, collisionRadius, collisionRadius)) {
                        // Skip self and passenger
                        if (nearby.equals(pet) || nearby.equals(player)) {
                            continue;
                        }

                        // Only damage living entities
                        if (!(nearby instanceof LivingEntity)) {
                            continue;
                        }

                        LivingEntity target = (LivingEntity) nearby;

                        // Skip if target is the pet's owner or in the same team
                        UUID ownerUuid = petManager.getPetOwner(pet);
                        if (ownerUuid != null && ownerUuid.equals(target.getUniqueId())) {
                            continue;
                        }

                        if (ownerUuid != null) {
                            TeamManager.PetTeam ownerTeam = teamManager.getPlayerTeam(ownerUuid);
                            if (ownerTeam != null && ownerTeam.hasMember(target.getUniqueId())) {
                                continue;
                            }
                        }

                        // Calculate damage based on current speed
                        double damage = petManager.calculateTruckDamage(pet, distance);

                        // Apply damage
                        target.damage(damage, pet);

                        // Record collision time
                        petManager.recordPetCollision(pet);

                        // Send message to rider
                        player.sendMessage(ChatColor.RED + "Collision! Dealt " + ChatColor.GOLD + String.format("%.1f", damage) + ChatColor.RED + " damage to " + ChatColor.YELLOW + target.getType().name() + ChatColor.GRAY + " (Speed: " + String.format("%.2f", distance) + ")");

                        break; // Only damage one entity per move
                    }
                }
            }
        }
    }

    /**
     * Handle shift key for dismounting from rideable pets
     */
    @EventHandler
    public void onPlayerToggleSneak(org.bukkit.event.player.PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();

        // Check if player is riding a pet
        if (player.getVehicle() == null) {
            return;
        }

        Entity vehicle = player.getVehicle();

        // Check if vehicle is a pet with RIDEABLE mode
        if (!petManager.isPet(vehicle) || !(vehicle instanceof LivingEntity)) {
            return;
        }

        LivingEntity pet = (LivingEntity) vehicle;

        // Check if RIDEABLE mode is enabled
        if (petManager.isPetRideable(pet)) {
            // Allow shift to dismount
            if (event.isSneaking()) {
                pet.removePassenger(player);
                player.sendMessage(ChatColor.GREEN + "You have dismounted from " + ChatColor.YELLOW + pet.getCustomName() + ChatColor.GREEN + "!");
            }
        }
    }

    /**
     * Handle double-tap space to dismount from rideable pets
     */
    @EventHandler
    public void onPlayerToggleFlight(org.bukkit.event.player.PlayerToggleFlightEvent event) {
        Player player = event.getPlayer();

        // Check if player is riding a pet
        if (player.getVehicle() == null) {
            return;
        }

        Entity vehicle = player.getVehicle();

        // Check if vehicle is a pet with RIDEABLE mode
        if (!petManager.isPet(vehicle) || !(vehicle instanceof LivingEntity)) {
            return;
        }

        LivingEntity pet = (LivingEntity) vehicle;

        // Check if RIDEABLE mode is enabled
        if (petManager.isPetRideable(pet)) {
            // Cancel flight toggle and dismount
            event.setCancelled(true);
            pet.removePassenger(player);
            player.sendMessage(ChatColor.GREEN + "You have dismounted from " + ChatColor.YELLOW + pet.getCustomName() + ChatColor.GREEN + "!");
        }
    }

    /**
     * Handle player dismounting from pet
     */
    @EventHandler
    public void onEntityDismount(org.bukkit.event.vehicle.VehicleExitEvent event) {
        Entity entity = event.getExited();

        if (!(entity instanceof Player)) {
            return;
        }

        Player player = (Player) entity;
        Entity vehicle = event.getVehicle();

        // Check if vehicle is a pet with RIDEABLE mode
        if (!petManager.isPet(vehicle) || !(vehicle instanceof LivingEntity)) {
            return;
        }

        LivingEntity pet = (LivingEntity) vehicle;

        // Check if RIDEABLE mode is enabled
        if (petManager.isPetRideable(pet)) {
            player.sendMessage(ChatColor.GREEN + "You have dismounted from " + ChatColor.YELLOW + pet.getCustomName() + ChatColor.GREEN + "!");
        }
    }
}