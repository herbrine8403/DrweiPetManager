package com.petbinder.commands;

import com.petbinder.PetBinder;
import com.petbinder.config.ConfigManager;
import com.petbinder.managers.PetManager;
import com.petbinder.managers.TeamManager;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PetCommand implements CommandExecutor {

    private final PetBinder plugin;
    private final PetManager petManager;
    private final TeamManager teamManager;
    private final ConfigManager configManager;

    public PetCommand(PetBinder plugin) {
        this.plugin = plugin;
        this.petManager = plugin.getPetManager();
        this.teamManager = plugin.getTeamManager();
        this.configManager = plugin.getConfigManager();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + configManager.getColoredMessage("player_only"));
            return true;
        }

        Player player = (Player) sender;

        if (args.length == 0) {
            sendHelp(player);
            return true;
        }

        String subCommand = args[0].toLowerCase();

        switch (subCommand) {
            case "bind":
                handleBind(player, args);
                break;
            case "list":
                handleList(player);
                break;
            case "portal":
                handlePortal(player, args);
                break;
            case "rename":
                handleRename(player, args);
                break;
            case "team":
                handleTeam(player, args);
                break;
            case "respawn":
                handleRespawn(player);
                break;
            case "op":
                handleOp(player, args);
                break;
            case "version":
                handleVersion(player);
                break;
            case "behavior":
                handleBehavior(player, args);
                break;
            case "effect":
                handleEffect(player, args);
                break;
            case "attribute":
                handleAttribute(player, args);
                break;
            case "unbind":
            case "release":
                handleUnbind(player, args);
                break;
            default:
                sendHelp(player);
                break;
        }

        return true;
    }

    /**
     * Get all pets a player can use (their own pets + team pets)
     */
    private List<LivingEntity> getAccessiblePets(Player player) {
        List<LivingEntity> accessiblePets = new ArrayList<>();
        
        // Add player's own pets
        accessiblePets.addAll(petManager.getPlayerPets(player));
        
        // Add team pets
        TeamManager.PetTeam team = teamManager.getPlayerTeam(player.getUniqueId());
        if (team != null) {
            for (java.util.UUID petUuid : team.getPets()) {
                for (org.bukkit.World world : plugin.getServer().getWorlds()) {
                    for (org.bukkit.entity.Entity entity : world.getEntities()) {
                        if (entity.getUniqueId().equals(petUuid) && entity instanceof LivingEntity) {
                            if (!accessiblePets.contains(entity)) {
                                accessiblePets.add((LivingEntity) entity);
                            }
                            break;
                        }
                    }
                }
            }
        }
        
        return accessiblePets;
    }

    /**
     * Check if a player can manage a specific pet
     */
    private boolean canManagePet(Player player, LivingEntity pet) {
        // Check if player owns the pet
        UUID ownerUuid = petManager.getPetOwner(pet);
        if (ownerUuid != null && ownerUuid.equals(player.getUniqueId())) {
            return true;
        }
        
        // Check if pet is in the player's team
        TeamManager.PetTeam team = teamManager.getPlayerTeam(player.getUniqueId());
        if (team != null && team.hasPet(pet.getUniqueId())) {
            return true;
        }
        
        return false;
    }

    private void sendHelp(Player player) {
        player.sendMessage(ChatColor.GOLD + "========== " + ChatColor.translateAlternateColorCodes('&', configManager.getMessage("plugin_name")) + " ==========");
        player.sendMessage(ChatColor.YELLOW + "/pet bind <type> <distance> <name> [public] [color]" + ChatColor.WHITE + " - " + configManager.getMessage("help_bind"));
        player.sendMessage(ChatColor.YELLOW + "/pet list" + ChatColor.WHITE + " - " + configManager.getMessage("help_list"));
        player.sendMessage(ChatColor.YELLOW + "/pet portal [index]" + ChatColor.WHITE + " - " + configManager.getMessage("help_portal"));
        player.sendMessage(ChatColor.YELLOW + "/pet rename <index> <name> [color]" + ChatColor.WHITE + " - " + configManager.getMessage("help_rename"));
        player.sendMessage(ChatColor.YELLOW + "/pet team <create|join|leave|info|addpet> [team] [pet_index]" + ChatColor.WHITE + " - " + configManager.getMessage("help_team"));
        player.sendMessage(ChatColor.YELLOW + "/pet behavior <index> <follow|stay|attack|guard|wander>" + ChatColor.WHITE + " - " + configManager.getMessage("help_behavior"));
        player.sendMessage(ChatColor.YELLOW + "/pet effect <index> <effect|invincible> [duration] [amplifier]" + ChatColor.WHITE + " - " + configManager.getMessage("help_effect"));
        player.sendMessage(ChatColor.YELLOW + "/pet attribute <index> [attribute] [value]" + ChatColor.WHITE + " - " + configManager.getMessage("help_attribute"));
        player.sendMessage(ChatColor.YELLOW + "/pet unbind [index]" + ChatColor.WHITE + " - " + configManager.getMessage("help_unbind"));
        player.sendMessage(ChatColor.YELLOW + "/pet respawn" + ChatColor.WHITE + " - " + configManager.getMessage("help_respawn"));
        player.sendMessage(ChatColor.YELLOW + "/pet op <action> [args]" + ChatColor.WHITE + " - " + configManager.getMessage("help_op"));
        player.sendMessage(ChatColor.YELLOW + "/pet version" + ChatColor.WHITE + " - " + configManager.getMessage("help_version"));
        player.sendMessage(ChatColor.GOLD + "=======================================");
    }

    private void handleBind(Player player, String[] args) {
        if (!player.hasPermission("petbinder.bind")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        if (args.length < 4) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_bind"));
            return;
        }

        // Parse format: <type> <distance> <name> [public] [color]
        String type = args[1];
        double distance = 10.0;
        String name = null;
        boolean isPublic = false;
        String color = "white";

        // Parse distance
        try {
            distance = Double.parseDouble(args[2]);
        } catch (NumberFormatException e) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_distance"));
            return;
        }

        // Parse name (can contain spaces, collect all remaining args until public or color)
        int nameIndex = 3;
        StringBuilder nameBuilder = new StringBuilder();
        for (int i = nameIndex; i < args.length; i++) {
            String arg = args[i];
            if (arg.equalsIgnoreCase("public")) {
                isPublic = true;
                break;
            }
            if (petManager.parseColor(arg) != null && arg.startsWith("&") || arg.startsWith("#") || arg.startsWith("&#")) {
                // This might be a color code, check if it's a valid color
                try {
                    petManager.parseColor(arg);
                    color = arg;
                    break;
                } catch (IllegalArgumentException e) {
                    // Not a valid color, treat as part of the name
                }
            }
            if (nameBuilder.length() > 0) {
                nameBuilder.append(" ");
            }
            nameBuilder.append(arg);
        }
        name = nameBuilder.toString();

        if (type.equalsIgnoreCase("nearest") || type.isEmpty()) {
            type = null;
        }

        if (name == null || name.isEmpty()) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_name"));
            return;
        }

        boolean success = petManager.bindPet(player, type, name, color, distance, isPublic);

        if (success) {
            List<LivingEntity> pets = petManager.getPlayerPets(player);
            LivingEntity pet = pets.get(pets.size() - 1);
            if (pet != null) {
                ChatColor chatColor = petManager.parseColor(color);
                String petType = petManager.getPetInfo(pet).getType();
                player.sendMessage(configManager.getColoredFormattedMessage("bind_success", "type", petType, "name", chatColor + name));
                player.sendMessage(configManager.getColoredFormattedMessage("bind_status", "status", isPublic ? configManager.getMessage("public") : configManager.getMessage("private")));
                player.sendMessage(configManager.getColoredFormattedMessage("bind_index", "index", String.valueOf(pets.size())));
            }
        } else {
            player.sendMessage(ChatColor.RED + configManager.getColoredFormattedMessage("bind_failed", "distance", String.valueOf(distance)));
        }
    }

    private void handleList(Player player) {
        if (!player.hasPermission("petbinder.list")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        List<LivingEntity> pets = getAccessiblePets(player);
        if (pets.isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("no_pet"));
            return;
        }

        player.sendMessage(ChatColor.translateAlternateColorCodes('&', configManager.getFormattedMessage("your_pets", "count", String.valueOf(pets.size()))));
        for (int i = 0; i < pets.size(); i++) {
            LivingEntity pet = pets.get(i);
            PetManager.PetInfo info = petManager.getPetInfo(pet);
            String name = pet.getCustomName();
            String type = info.getType();
            boolean isPublic = info.isPublic();
            String behavior = info.getBehavior();

            UUID ownerUuid = petManager.getPetOwner(pet);
            boolean isOwner = ownerUuid != null && ownerUuid.equals(player.getUniqueId());

            // Check if pet is in a team
            boolean isInTeam = teamManager.isPetInTeam(pet);

            // Determine status display
            String statusDisplay;
            if (isInTeam && !isOwner) {
                statusDisplay = ChatColor.GOLD + configManager.getMessage("team_shared");
            } else if (isPublic) {
                statusDisplay = ChatColor.GOLD + configManager.getMessage("public");
            } else {
                statusDisplay = ChatColor.AQUA + configManager.getMessage("private");
            }

            String ownerInfo = isOwner ? configManager.getMessage("owner") : configManager.getMessage("team_shared");

            player.sendMessage(ChatColor.WHITE + "[" + ChatColor.YELLOW + (i + 1) + ChatColor.WHITE + "] " +
                configManager.getMessage("pet_name") + ": " + (name != null ? name : "None") + " | " +
                configManager.getMessage("pet_type") + ": " + type + " | " +
                configManager.getMessage("pet_health") + ": " + ChatColor.RED + String.format("%.1f", pet.getHealth()) + ChatColor.WHITE + "/" + ChatColor.RED + String.format("%.1f", pet.getMaxHealth()) + " | " +
                configManager.getMessage("pet_status") + ": " + statusDisplay + " | " +
                configManager.getMessage("pet_behavior") + ": " + ChatColor.YELLOW + behavior + " | " +
                ChatColor.GRAY + ownerInfo);
        }
    }

    private void handlePortal(Player player, String[] args) {
        if (!player.hasPermission("petbinder.portal")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        List<LivingEntity> pets = getAccessiblePets(player);
        if (pets.isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("no_pet_portal"));
            return;
        }

        int index = 0;
        if (args.length >= 2) {
            try {
                index = Integer.parseInt(args[1]) - 1;
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_index"));
                return;
            }
        }

        if (index < 0 || index >= pets.size()) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_pet_index"));
            return;
        }

        LivingEntity pet = pets.get(index);
        if (pet != null) {
            // Check if pet is valid and alive
            if (pet.isDead()) {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("pet_dead"));
                return;
            }

            // Check if pet is in the same world
            if (!pet.getWorld().equals(player.getWorld())) {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("pet_different_world"));
            }

            // Get player's location
            org.bukkit.Location targetLocation = player.getLocation().clone();

            // Mark pet as teleporting to prevent event cancellation
            petManager.markPetTeleporting(pet);

            // Teleport pet to player's location
            boolean success = pet.teleport(targetLocation, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);

            // Unmark pet after teleport attempt
            petManager.unmarkPetTeleporting(pet);

            if (success) {
                // Make sure the pet follows the player after teleport
                if (pet instanceof Tameable) {
                    Tameable tameable = (Tameable) pet;
                    tameable.setTamed(true);
                    tameable.setOwner(player);
                }

                // Clear the pet's target so it doesn't try to attack something far away
                if (pet instanceof org.bukkit.entity.Mob) {
                    ((org.bukkit.entity.Mob) pet).setTarget(null);
                }

                player.sendMessage(configManager.getColoredFormattedMessage("portal_success", "index", String.valueOf(index + 1)));
            } else {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("teleport_failed"));
            }
        }
    }

    private void handleRename(Player player, String[] args) {
        if (!player.hasPermission("petbinder.rename")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        List<LivingEntity> pets = getAccessiblePets(player);
        if (pets.isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("no_pet_rename"));
            return;
        }

        if (args.length < 3) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_rename"));
            return;
        }

        int index;
        try {
            index = Integer.parseInt(args[1]) - 1;
        } catch (NumberFormatException e) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_index"));
            return;
        }

        if (index < 0 || index >= pets.size()) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_pet_index"));
            return;
        }

        LivingEntity pet = pets.get(index);
        if (pet != null) {
            // Check if player can manage this pet
            if (!canManagePet(player, pet)) {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("cannot_manage_pet"));
                return;
            }

            String name = args[2];
            String color = args.length >= 4 ? args[3] : "white";
            ChatColor chatColor = petManager.parseColor(color);
            String coloredName = chatColor + name;

            pet.setCustomName(coloredName);
            pet.setCustomNameVisible(true);

            PetManager.PetInfo info = petManager.getPetInfo(pet);
            info.setName(name);
            info.setColor(color);

            player.sendMessage(configManager.getColoredFormattedMessage("rename_success", "index", String.valueOf(index + 1), "name", coloredName));
        }
    }

    private void handleTeam(Player player, String[] args) {
        if (!player.hasPermission("petbinder.team")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        if (args.length < 2) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_team"));
            return;
        }

        String action = args[1].toLowerCase();

        switch (action) {
            case "create":
                if (args.length < 3) {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_team_create"));
                    return;
                }
                String teamName = args[2];
                if (teamManager.createTeam(teamName, player.getUniqueId())) {
                    player.sendMessage(configManager.getColoredFormattedMessage("team_created", "team", teamName));
                } else {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("team_exists"));
                }
                break;
            case "join":
                if (args.length < 3) {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_team_join"));
                    return;
                }
                String joinTeam = args[2];
                if (teamManager.addPlayerToTeam(joinTeam, player.getUniqueId())) {
                    player.sendMessage(configManager.getColoredFormattedMessage("team_joined", "team", joinTeam));
                } else {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("team_not_found"));
                }
                break;
            case "leave":
                TeamManager.PetTeam currentTeam = teamManager.getPlayerTeam(player.getUniqueId());
                if (currentTeam != null) {
                    teamManager.removePlayerFromTeam(currentTeam.getName(), player.getUniqueId());
                    player.sendMessage(configManager.getColoredFormattedMessage("team_left", "team", currentTeam.getName()));
                } else {
                    player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("not_in_team"));
                }
                break;
            case "info":
                TeamManager.PetTeam infoTeam = teamManager.getPlayerTeam(player.getUniqueId());
                if (infoTeam != null) {
                    player.sendMessage(ChatColor.translateAlternateColorCodes('&', configManager.getFormattedMessage("team_info")));
                    player.sendMessage(ChatColor.WHITE + configManager.getMessage("team_name") + ": " + infoTeam.getName());
                    player.sendMessage(ChatColor.WHITE + configManager.getMessage("team_owner") + ": " + plugin.getServer().getOfflinePlayer(infoTeam.getOwner()).getName());
                    player.sendMessage(ChatColor.WHITE + configManager.getMessage("team_members") + ": " + infoTeam.getMembers().size());
                    player.sendMessage(ChatColor.WHITE + configManager.getMessage("team_pets") + ": " + infoTeam.getPets().size());
                } else {
                    player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("not_in_team"));
                }
                break;
            case "addpet":
                if (args.length < 4) {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_team_addpet"));
                    return;
                }
                String addPetTeam = args[2];
                int petIndex;
                try {
                    petIndex = Integer.parseInt(args[3]) - 1;
                } catch (NumberFormatException e) {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_index"));
                    return;
                }

                List<LivingEntity> playerPets = petManager.getPlayerPets(player);
                if (petIndex < 0 || petIndex >= playerPets.size()) {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_pet_index"));
                    return;
                }

                LivingEntity pet = playerPets.get(petIndex);
                if (teamManager.addPetToTeam(addPetTeam, pet)) {
                    player.sendMessage(configManager.getColoredFormattedMessage("pet_added_to_team", "index", String.valueOf(petIndex + 1), "team", addPetTeam));
                } else {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("team_not_found"));
                }
                break;
            default:
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_team_action"));
                break;
        }
    }

    private void handleRespawn(Player player) {
        if (!player.hasPermission("petbinder.respawn")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        List<com.petbinder.managers.PetManager.DeadPetInfo> deadPets = petManager.getDeadPets(player);

        if (deadPets.isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("no_pet"));
            return;
        }

        // Respawn the first dead pet (or specific index if provided)
        LivingEntity newPet = petManager.respawnPet(player, 0);

        if (newPet != null) {
            com.petbinder.managers.PetManager.DeadPetInfo info = deadPets.get(0);
            ChatColor chatColor = petManager.parseColor(info.getColor());
            player.sendMessage(configManager.getColoredFormattedMessage("respawn_success", "type", info.getType(), "name", chatColor + info.getName()));
        } else {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("respawn_failed"));
        }
    }

    private void handleOp(Player player, String[] args) {
        if (!player.hasPermission("petbinder.op")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        if (args.length < 2) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_op"));
            return;
        }

        String action = args[1].toLowerCase();

        switch (action) {
            case "list":
                player.sendMessage(ChatColor.translateAlternateColorCodes('&', configManager.getFormattedMessage("all_pets")));
                for (java.util.UUID petUuid : petManager.getPetOwners().keySet()) {
                    for (org.bukkit.World world : plugin.getServer().getWorlds()) {
                        for (org.bukkit.entity.Entity entity : world.getEntities()) {
                            if (entity.getUniqueId().equals(petUuid) && entity instanceof LivingEntity) {
                                LivingEntity pet = (LivingEntity) entity;
                                java.util.UUID ownerUuid = petManager.getPetOwner(entity);
                                Player owner = plugin.getServer().getPlayer(ownerUuid);
                                String ownerName = owner != null ? owner.getName() : "Unknown";
                                boolean isPublic = petManager.isPetPublic(pet);
                                player.sendMessage(ChatColor.WHITE + "- " + pet.getType().name() + " " + configManager.getMessage("owned_by") + " " + ChatColor.GOLD + ownerName + " [" + (isPublic ? ChatColor.GOLD + configManager.getMessage("public") : ChatColor.AQUA + configManager.getMessage("private")) + ChatColor.WHITE + "]");
                                break;
                            }
                        }
                    }
                }
                break;
            case "remove":
                if (args.length < 3) {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_op_remove"));
                    return;
                }
                Player target = plugin.getServer().getPlayer(args[2]);
                if (target == null) {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("player_not_found"));
                    return;
                }
                List<LivingEntity> targetPets = petManager.getPlayerPets(target);
                if (!targetPets.isEmpty()) {
                    for (LivingEntity pet : targetPets) {
                        petManager.removePet(pet);
                    }
                    player.sendMessage(configManager.getColoredFormattedMessage("removed_all_pets", "player", target.getName(), "count", String.valueOf(targetPets.size())));
                } else {
                    player.sendMessage(ChatColor.YELLOW + configManager.getColoredFormattedMessage("player_no_pet", "player", target.getName()));
                }
                break;
            case "config":
                handleOpConfig(player, args);
                break;
            case "reload":
                configManager.reloadConfig();
                player.sendMessage(ChatColor.GREEN + "Configuration reloaded!");
                break;
            case "save":
                player.sendMessage(ChatColor.YELLOW + "Saving pet data...");
                plugin.savePets();
                player.sendMessage(ChatColor.GREEN + "Pet data saved successfully!");
                break;
            case "load":
                player.sendMessage(ChatColor.YELLOW + "Loading pet data...");
                plugin.getDataManager().loadPets();
                player.sendMessage(ChatColor.GREEN + "Pet data loaded successfully!");
                break;
            default:
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_op_action"));
                sendOpHelp(player);
                break;
        }
    }

    private void handleOpConfig(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(ChatColor.RED + "Usage: /pet op config <maxpets|allowcmd|denycmd|allowfeat|denyfeat|blocktype|unblocktype|maxdamage> [args]");
            return;
        }

        String configAction = args[2].toLowerCase();

        switch (configAction) {
            case "maxpets":
                if (args.length < 4) {
                    int current = configManager.getMaxPetsPerPlayer();
                    player.sendMessage(ChatColor.WHITE + "Max pets per player: " + (current == 0 ? ChatColor.GREEN + "Unlimited" : ChatColor.YELLOW + String.valueOf(current)));
                } else {
                    try {
                        int max = Integer.parseInt(args[3]);
                        configManager.setMaxPetsPerPlayer(max);
                        player.sendMessage(ChatColor.GREEN + "Max pets per player set to: " + (max == 0 ? "Unlimited" : String.valueOf(max)));
                    } catch (NumberFormatException e) {
                        player.sendMessage(ChatColor.RED + "Invalid number!");
                    }
                }
                break;
            case "allowcmd":
                if (args.length < 4) {
                    player.sendMessage(ChatColor.RED + "Usage: /pet op config allowcmd <command>");
                    return;
                }
                String cmd = args[3].toLowerCase();
                configManager.setCommandAllowed(cmd, true);
                player.sendMessage(ChatColor.GREEN + "Command '" + cmd + "' is now allowed for normal players");
                break;
            case "denycmd":
                if (args.length < 4) {
                    player.sendMessage(ChatColor.RED + "Usage: /pet op config denycmd <command>");
                    return;
                }
                String denyCmd = args[3].toLowerCase();
                configManager.setCommandAllowed(denyCmd, false);
                player.sendMessage(ChatColor.RED + "Command '" + denyCmd + "' is now denied for normal players");
                break;
            case "allowfeat":
                if (args.length < 4) {
                    player.sendMessage(ChatColor.RED + "Usage: /pet op config allowfeat <feature>");
                    return;
                }
                String feat = args[3].toLowerCase();
                configManager.setFeatureAllowed(feat, true);
                player.sendMessage(ChatColor.GREEN + "Feature '" + feat + "' is now allowed for normal players");
                break;
            case "denyfeat":
                if (args.length < 4) {
                    player.sendMessage(ChatColor.RED + "Usage: /pet op config denyfeat <feature>");
                    return;
                }
                String denyFeat = args[3].toLowerCase();
                configManager.setFeatureAllowed(denyFeat, false);
                player.sendMessage(ChatColor.RED + "Feature '" + denyFeat + "' is now denied for normal players");
                break;
            case "blocktype":
                if (args.length < 4) {
                    player.sendMessage(ChatColor.RED + "Usage: /pet op config blocktype <entity_type>");
                    return;
                }
                String blockType = args[3].toUpperCase();
                configManager.setEntityTypeBlocked(blockType, true);
                player.sendMessage(ChatColor.RED + "Entity type '" + blockType + "' is now blocked");
                break;
            case "unblocktype":
                if (args.length < 4) {
                    player.sendMessage(ChatColor.RED + "Usage: /pet op config unblocktype <entity_type>");
                    return;
                }
                String unblockType = args[3].toUpperCase();
                configManager.setEntityTypeBlocked(unblockType, false);
                player.sendMessage(ChatColor.GREEN + "Entity type '" + unblockType + "' is now allowed");
                break;
            case "maxdamage":
                if (args.length < 4) {
                    int current = configManager.getMaxTruckDamage();
                    player.sendMessage(ChatColor.WHITE + "Max TRUCK damage: " + (current == 0 ? ChatColor.GREEN + "Unlimited" : ChatColor.YELLOW + String.valueOf(current)));
                } else {
                    try {
                        int max = Integer.parseInt(args[3]);
                        configManager.setMaxTruckDamage(max);
                        player.sendMessage(ChatColor.GREEN + "Max TRUCK damage set to: " + (max == 0 ? "Unlimited" : String.valueOf(max)));
                    } catch (NumberFormatException e) {
                        player.sendMessage(ChatColor.RED + "Invalid number!");
                    }
                }
                break;
            default:
                player.sendMessage(ChatColor.RED + "Unknown config action!");
                break;
        }
    }

    private void sendOpHelp(Player player) {
        player.sendMessage(ChatColor.GOLD + "=== OP Commands ===");
        player.sendMessage(ChatColor.YELLOW + "/pet op list" + ChatColor.WHITE + " - List all pets");
        player.sendMessage(ChatColor.YELLOW + "/pet op remove <player>" + ChatColor.WHITE + " - Remove all pets from a player");
        player.sendMessage(ChatColor.YELLOW + "/pet op config maxpets [number]" + ChatColor.WHITE + " - Set max pets per player (0 = unlimited)");
        player.sendMessage(ChatColor.YELLOW + "/pet op config allowcmd <command>" + ChatColor.WHITE + " - Allow a command for normal players");
        player.sendMessage(ChatColor.YELLOW + "/pet op config denycmd <command>" + ChatColor.WHITE + " - Deny a command for normal players");
        player.sendMessage(ChatColor.YELLOW + "/pet op config allowfeat <feature>" + ChatColor.WHITE + " - Allow a feature for normal players");
        player.sendMessage(ChatColor.YELLOW + "/pet op config denyfeat <feature>" + ChatColor.WHITE + " - Deny a feature for normal players");
        player.sendMessage(ChatColor.YELLOW + "/pet op config blocktype <type>" + ChatColor.WHITE + " - Block an entity type");
        player.sendMessage(ChatColor.YELLOW + "/pet op config unblocktype <type>" + ChatColor.WHITE + " - Unblock an entity type");
        player.sendMessage(ChatColor.YELLOW + "/pet op config maxdamage [number]" + ChatColor.WHITE + " - Set max TRUCK damage (0 = unlimited)");
        player.sendMessage(ChatColor.YELLOW + "/pet op reload" + ChatColor.WHITE + " - Reload configuration");
        player.sendMessage(ChatColor.YELLOW + "/pet op save" + ChatColor.WHITE + " - Save pet data to file");
        player.sendMessage(ChatColor.YELLOW + "/pet op load" + ChatColor.WHITE + " - Load pet data from file");
        player.sendMessage(ChatColor.GRAY + "Available commands: bind, list, portal, rename, team, behavior, effect, attribute, unbind, respawn");
        player.sendMessage(ChatColor.GRAY + "Available features: truck, rideable, invincible, seckill, public-pets, team-system");
    }

    private void handleVersion(Player player) {
        player.sendMessage(ChatColor.translateAlternateColorCodes('&', configManager.getFormattedMessage("plugin_name") + " v" + plugin.getDescription().getVersion()));
        player.sendMessage(ChatColor.WHITE + configManager.getMessage("plugin_description"));
    }

    private void handleBehavior(Player player, String[] args) {
        if (!player.hasPermission("petbinder.behavior")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        List<LivingEntity> pets = getAccessiblePets(player);
        if (pets.isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("no_pet_behavior"));
            return;
        }

        if (args.length < 3) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_behavior"));
            return;
        }

        int index;
        try {
            index = Integer.parseInt(args[1]) - 1;
        } catch (NumberFormatException e) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_index"));
            return;
        }

        if (index < 0 || index >= pets.size()) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_pet_index"));
            return;
        }

        String behavior = args[2].toLowerCase();

        if (!isValidBehavior(behavior)) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_behavior"));
            return;
        }

        LivingEntity pet = pets.get(index);
        if (pet != null) {
            // Check if player can manage this pet
            if (!canManagePet(player, pet)) {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("cannot_manage_pet"));
                return;
            }

            petManager.setPetBehavior(pet, behavior);
            player.sendMessage(configManager.getColoredFormattedMessage("behavior_set", "index", String.valueOf(index + 1), "behavior", behavior));
        }
    }

    private boolean isValidBehavior(String behavior) {
        return behavior.equals("follow") || behavior.equals("stay") || behavior.equals("attack") || behavior.equals("guard") || behavior.equals("wander");
    }

    private void handleUnbind(Player player, String[] args) {
        if (!player.hasPermission("petbinder.unbind")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        List<LivingEntity> pets = petManager.getPlayerPets(player);
        if (pets.isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("no_pet_unbind"));
            return;
        }

        if (args.length >= 2) {
            // Remove specific pet by index
            int index;
            try {
                index = Integer.parseInt(args[1]) - 1;
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_index"));
                return;
            }

            if (index < 0 || index >= pets.size()) {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_pet_index"));
                return;
            }

            LivingEntity pet = pets.get(index);
            if (pet != null) {
                petManager.removePet(pet);
                player.sendMessage(configManager.getColoredFormattedMessage("unbind_success_index", "index", String.valueOf(index + 1)));
            }
        } else {
            // Remove all pets
            for (LivingEntity pet : pets) {
                petManager.removePet(pet);
            }
            player.sendMessage(configManager.getColoredFormattedMessage("unbind_all_success", "count", String.valueOf(pets.size())));
        }
    }

    private void handleEffect(Player player, String[] args) {
        if (!player.hasPermission("petbinder.effect")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        List<LivingEntity> pets = getAccessiblePets(player);
        if (pets.isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("no_pet"));
            return;
        }

        if (args.length < 2) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_effect"));
            return;
        }

        int index;
        try {
            index = Integer.parseInt(args[1]) - 1;
        } catch (NumberFormatException e) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_index"));
            return;
        }

        if (index < 0 || index >= pets.size()) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_pet_index"));
            return;
        }

        LivingEntity pet = pets.get(index);
        if (pet != null) {
            if (!canManagePet(player, pet)) {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("cannot_manage_pet"));
                return;
            }

            String effectName = args[2].toLowerCase();

            if (effectName.equals("invincible")) {
                // Apply all positive effects at max level
                petManager.applyInvincibleBuffs(pet);
                player.sendMessage(ChatColor.GREEN + configManager.getFormattedMessage("invincible_applied", "index", String.valueOf(index + 1)));
            } else {
                // Apply specific effect
                org.bukkit.potion.PotionEffectType effectType = org.bukkit.potion.PotionEffectType.getByName(effectName.toUpperCase());
                if (effectType == null) {
                    player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_effect_type"));
                    return;
                }

                int duration = args.length >= 4 ? Integer.parseInt(args[3]) : 600; // Default 30 seconds
                int amplifier = args.length >= 5 ? Integer.parseInt(args[4]) : 0;

                org.bukkit.potion.PotionEffect effect = new org.bukkit.potion.PotionEffect(
                    effectType,
                    duration * 20, // Convert seconds to ticks
                    amplifier,
                    false,
                    false
                );

                pet.addPotionEffect(effect);
                player.sendMessage(ChatColor.GREEN + configManager.getFormattedMessage("effect_applied", "effect", effectType.getName(), "index", String.valueOf(index + 1)));
            }
        }
    }

    private void handleAttribute(Player player, String[] args) {
        if (!player.hasPermission("petbinder.attribute")) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("no_permission"));
            return;
        }

        List<LivingEntity> pets = getAccessiblePets(player);
        if (pets.isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + configManager.getColoredMessage("no_pet"));
            return;
        }

        if (args.length < 2) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_attribute"));
            return;
        }

        int index;
        try {
            index = Integer.parseInt(args[1]) - 1;
        } catch (NumberFormatException e) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_index"));
            return;
        }

        if (index < 0 || index >= pets.size()) {
            player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_pet_index"));
            return;
        }

        LivingEntity pet = pets.get(index);
        if (pet != null) {
            if (!canManagePet(player, pet)) {
                player.sendMessage(ChatColor.RED + configManager.getColoredMessage("cannot_manage_pet"));
                return;
            }

            if (args.length == 2) {
                // Show all attributes
                player.sendMessage(ChatColor.GREEN + configManager.getFormattedMessage("pet_attributes_header", "index", String.valueOf(index + 1)));
                for (org.bukkit.attribute.Attribute attribute : org.bukkit.attribute.Attribute.values()) {
                    if (pet.getAttribute(attribute) != null) {
                        Double modifiedValue = petManager.getPetAttribute(pet, attribute);
                        String status = modifiedValue != null ? ChatColor.GOLD + configManager.getMessage("attribute_modified") : ChatColor.GRAY + configManager.getMessage("attribute_default");
                        player.sendMessage(ChatColor.WHITE + attribute.name() + ": " + ChatColor.AQUA + String.format("%.2f", pet.getAttribute(attribute).getBaseValue()) + status);
                    }
                }
                boolean invincible = petManager.isPetInvincible(pet);
                player.sendMessage(ChatColor.WHITE + "Invincible: " + (invincible ? ChatColor.GREEN + configManager.getMessage("invincible_enabled") : ChatColor.RED + configManager.getMessage("invincible_disabled")));
                boolean truck = petManager.isPetTruck(pet);
                player.sendMessage(ChatColor.WHITE + "TRUCK: " + (truck ? ChatColor.GREEN + configManager.getMessage("truck_enabled") : ChatColor.RED + configManager.getMessage("truck_disabled")));
                if (truck) {
                    player.sendMessage(ChatColor.GRAY + configManager.getMessage("truck_min_speed").replace("{value}", String.format("%.2f", petManager.getPetTruckMinSpeed(pet))));
                    boolean seckill = petManager.isPetTruckSeckill(pet);
                    if (seckill) {
                        player.sendMessage(ChatColor.GOLD + configManager.getMessage("truck_seckill_mode"));
                    } else {
                        player.sendMessage(ChatColor.GRAY + configManager.getMessage("truck_damage_formula"));
                    }
                }
                boolean rideable = petManager.isPetRideable(pet);
                player.sendMessage(ChatColor.WHITE + "RIDEABLE: " + (rideable ? ChatColor.GREEN + configManager.getMessage("rideable_enabled") : ChatColor.RED + configManager.getMessage("rideable_disabled")));
            } else {
                String attrName = args[2].toLowerCase();

                if (attrName.equals("invincible")) {
                    // Toggle invincible status
                    boolean current = petManager.isPetInvincible(pet);
                    petManager.setPetInvincible(pet, !current);
                    String status = !current ? ChatColor.GREEN + configManager.getMessage("invincible_enabled") : ChatColor.RED + configManager.getMessage("invincible_disabled");
                    player.sendMessage(ChatColor.GREEN + configManager.getFormattedMessage("invincible_status", "index", String.valueOf(index + 1), "status", status));
                } else if (attrName.equals("truck")) {
                    // Toggle TRUCK mode
                    boolean current = petManager.isPetTruck(pet);
                    boolean seckill = false;
                    double minSpeed = 0.5;
                    
                    // Parse parameters
                    int paramIndex = 3;
                    if (args.length >= paramIndex + 1) {
                        try {
                            minSpeed = Double.parseDouble(args[paramIndex]);
                            paramIndex++;
                        } catch (NumberFormatException e) {
                            // Not a number, might be "seckill"
                        }
                    }
                    
                    // Check for seckill parameter
                    if (args.length >= paramIndex + 1 && args[paramIndex].equalsIgnoreCase("seckill")) {
                        seckill = true;
                    }
                    
                    petManager.setPetTruck(pet, !current, minSpeed, seckill);
                    String status = !current ? ChatColor.GREEN + configManager.getMessage("invincible_enabled") : ChatColor.RED + configManager.getMessage("invincible_disabled");
                    player.sendMessage(ChatColor.GREEN + configManager.getFormattedMessage("truck_status", "index", String.valueOf(index + 1), "status", status));
                    if (!current) {
                        player.sendMessage(ChatColor.GRAY + configManager.getMessage("truck_min_speed").replace("{value}", String.valueOf(minSpeed)));
                        if (seckill) {
                            player.sendMessage(ChatColor.GOLD + configManager.getMessage("truck_seckill_mode"));
                        } else {
                            player.sendMessage(ChatColor.GRAY + configManager.getMessage("truck_damage_formula"));
                        }
                    }
                } else if (attrName.equals("rideable")) {
                    // Toggle RIDEABLE mode
                    boolean current = petManager.isPetRideable(pet);
                    petManager.setPetRideable(pet, !current);
                    String status = !current ? ChatColor.GREEN + configManager.getMessage("invincible_enabled") : ChatColor.RED + configManager.getMessage("invincible_disabled");
                    player.sendMessage(ChatColor.GREEN + configManager.getFormattedMessage("rideable_status", "index", String.valueOf(index + 1), "status", status));
                    if (!current) {
                        player.sendMessage(ChatColor.GRAY + configManager.getMessage("rideable_instruction"));
                        player.sendMessage(ChatColor.GRAY + configManager.getMessage("rideable_controls"));
                    }
                } else {
                    // Set attribute value
                    if (args.length < 4) {
                        player.sendMessage(ChatColor.RED + configManager.getColoredMessage("usage_attribute_value"));
                        return;
                    }

                    org.bukkit.attribute.Attribute attribute;
                    try {
                        attribute = org.bukkit.attribute.Attribute.valueOf(attrName.toUpperCase());
                    } catch (IllegalArgumentException e) {
                        player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_attribute"));
                        return;
                    }

                    if (pet.getAttribute(attribute) == null) {
                        player.sendMessage(ChatColor.RED + configManager.getColoredMessage("pet_no_attribute"));
                        return;
                    }

                    double value;
                    try {
                        value = Double.parseDouble(args[3]);
                    } catch (NumberFormatException e) {
                        player.sendMessage(ChatColor.RED + configManager.getColoredMessage("invalid_attribute_value"));
                        return;
                    }

                    petManager.setPetAttribute(pet, attribute, value);
                    player.sendMessage(ChatColor.GREEN + configManager.getFormattedMessage("attribute_set", "attribute", attribute.name(), "value", ChatColor.AQUA + String.valueOf(value), "index", String.valueOf(index + 1)));
                }
            }
        }
    }
}