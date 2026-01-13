package com.petbinder.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class PetTabCompleter implements TabCompleter {

    private CommandSender sender;

    private static final List<String> SUB_COMMANDS = Arrays.asList(
            "bind", "list", "portal", "rename", "team", "respawn", "op", "version", "behavior", "effect", "attribute", "unbind", "release"
    );

    private static final List<String> COLOR_NAMES = Arrays.asList(
            "white", "black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
            "dark_purple", "gold", "gray", "dark_gray", "blue", "green",
            "aqua", "red", "light_purple", "yellow", "reset"
    );

    private static final List<String> LEGACY_COLORS = Arrays.asList(
            "&0", "&1", "&2", "&3", "&4", "&5", "&6", "&7", "&8", "&9",
            "&a", "&b", "&c", "&d", "&e", "&f"
    );

    private static final List<String> TEAM_ACTIONS = Arrays.asList("create", "join", "leave", "info", "addpet");
    private static final List<String> OP_ACTIONS = Arrays.asList("list", "remove", "config", "reload", "save", "load");
    private static final List<String> OP_CONFIG_ACTIONS = Arrays.asList("maxpets", "allowcmd", "denycmd", "allowfeat", "denyfeat", "blocktype", "unblocktype", "maxdamage");
    private static final List<String> PET_COMMANDS = Arrays.asList("bind", "list", "portal", "rename", "team", "behavior", "effect", "attribute", "unbind", "respawn");
    private static final List<String> PET_FEATURES = Arrays.asList("truck", "rideable", "invincible", "seckill", "public-pets", "team-system");
    private static final List<String> BEHAVIOR_TYPES = Arrays.asList("follow", "stay", "attack", "guard", "wander");

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        this.sender = sender;
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            // First argument is the sub-command
            String input = args[0].toLowerCase();
            completions.addAll(SUB_COMMANDS.stream()
                    .filter(cmd -> cmd.startsWith(input))
                    .collect(Collectors.toList()));
        } else if (args.length == 2) {
            // Second argument depends on the sub-command
            String subCommand = args[0].toLowerCase();
            String input = args[1].toLowerCase();

            switch (subCommand) {
                case "bind":
                    // Second argument is the entity type
                    completions.add("<type>");
                    completions.add("nearest");
                    for (org.bukkit.entity.EntityType type : org.bukkit.entity.EntityType.values()) {
                        if (type.isAlive() && type != org.bukkit.entity.EntityType.PLAYER && type != org.bukkit.entity.EntityType.ARMOR_STAND) {
                            if (type.name().toLowerCase().startsWith(input)) {
                                completions.add(type.name());
                            }
                        }
                    }
                    break;
                case "rename":
                case "portal":
                case "behavior":
                case "effect":
                case "attribute":
                case "unbind":
                    // Second argument is the pet index
                    completions.add("<index>");
                    completions.addAll(getPetIndexCompletions(input));
                    break;
                case "team":
                    // Team actions
                    completions.addAll(TEAM_ACTIONS.stream()
                            .filter(action -> action.startsWith(input))
                            .collect(Collectors.toList()));
                    break;
                case "op":
                    // Op actions
                    completions.addAll(OP_ACTIONS.stream()
                            .filter(action -> action.startsWith(input))
                            .collect(Collectors.toList()));
                    break;
            }
        } else if (args.length == 3) {
            // Third argument depends on the sub-command
            String subCommand = args[0].toLowerCase();
            String input = args[2].toLowerCase();

            switch (subCommand) {
                case "bind":
                    // Third argument is the distance
                    completions.add("<distance>");
                    completions.add("5");
                    completions.add("10");
                    completions.add("15");
                    completions.add("20");
                    break;
                case "rename":
                    // Third argument is the name
                    completions.add("<name>");
                    break;
                case "behavior":
                    // Third argument is the behavior type
                    completions.addAll(BEHAVIOR_TYPES.stream()
                            .filter(type -> type.startsWith(input))
                            .collect(Collectors.toList()));
                    break;
                case "effect":
                    // Third argument is the effect type or "invincible"
                    completions.add("invincible");
                    completions.add("SPEED");
                    completions.add("STRENGTH");
                    completions.add("REGENERATION");
                    completions.add("RESISTANCE");
                    completions.add("JUMP_BOOST");
                    for (org.bukkit.potion.PotionEffectType effectType : org.bukkit.potion.PotionEffectType.values()) {
                        if (effectType != null && effectType.getName().toLowerCase().startsWith(input)) {
                            completions.add(effectType.getName());
                        }
                    }
                    break;
                case "attribute":
                    // Third argument is the attribute name or special modes
                    completions.add("invincible");
                    completions.add("truck");
                    completions.add("rideable");
                    completions.add("GENERIC_MAX_HEALTH");
                    completions.add("GENERIC_MOVEMENT_SPEED");
                    completions.add("GENERIC_ATTACK_DAMAGE");
                    for (org.bukkit.attribute.Attribute attribute : org.bukkit.attribute.Attribute.values()) {
                        if (attribute.name().toLowerCase().startsWith(input)) {
                            completions.add(attribute.name());
                        }
                    }
                    break;
                case "team":
                    // Third argument depends on team action
                    if (args[1].equalsIgnoreCase("create") || args[1].equalsIgnoreCase("join")) {
                        completions.add("<team_name>");
                    } else if (args[1].equalsIgnoreCase("addpet")) {
                        completions.add("<team_name>");
                        completions.addAll(getTeamNames(input));
                    }
                    break;
                case "op":
                    // Third argument depends on op action
                    if (args[1].equalsIgnoreCase("remove")) {
                        completions.addAll(getOnlinePlayers(input));
                    } else if (args[1].equalsIgnoreCase("config")) {
                        completions.addAll(OP_CONFIG_ACTIONS.stream()
                                .filter(action -> action.startsWith(input))
                                .collect(Collectors.toList()));
                    }
                    break;
            }
        } else if (args.length == 4) {
            // Fourth argument depends on the sub-command
            String subCommand = args[0].toLowerCase();
            String input = args[3].toLowerCase();

            switch (subCommand) {
                case "bind":
                    // Fourth argument is the name (or "public" or color)
                    completions.add("<name>");
                    completions.add("public");
                    break;
                case "rename":
                    // Fourth argument is the color
                    completions.addAll(getColorCompletions(input));
                    break;
                case "effect":
                    // Fourth argument is the effect duration (in seconds)
                    if (!args[2].equalsIgnoreCase("invincible")) {
                        completions.add("<duration>");
                        completions.add("30");
                        completions.add("60");
                        completions.add("120");
                        completions.add("300");
                    }
                    break;
                case "attribute":
                    // Fourth argument depends on the attribute
                    if (args[2].equalsIgnoreCase("truck")) {
                        completions.add("<min_speed>");
                        completions.add("0.5");
                        completions.add("1.0");
                        completions.add("2.0");
                    } else if (!args[2].equalsIgnoreCase("invincible") && 
                               !args[2].equalsIgnoreCase("truck") && 
                               !args[2].equalsIgnoreCase("rideable")) {
                        completions.add("<value>");
                        completions.add("1.0");
                        completions.add("2.0");
                        completions.add("5.0");
                        completions.add("10.0");
                    }
                    break;
                case "op":
                    // Fourth argument depends on config action
                    if (args[1].equalsIgnoreCase("config")) {
                        if (args[2].equalsIgnoreCase("allowcmd") || args[2].equalsIgnoreCase("denycmd")) {
                            completions.addAll(PET_COMMANDS.stream()
                                    .filter(cmd -> cmd.startsWith(input))
                                    .collect(Collectors.toList()));
                        } else if (args[2].equalsIgnoreCase("allowfeat") || args[2].equalsIgnoreCase("denyfeat")) {
                            completions.addAll(PET_FEATURES.stream()
                                    .filter(feat -> feat.startsWith(input))
                                    .collect(Collectors.toList()));
                        } else if (args[2].equalsIgnoreCase("blocktype") || args[2].equalsIgnoreCase("unblocktype")) {
                            for (org.bukkit.entity.EntityType type : org.bukkit.entity.EntityType.values()) {
                                if (type.isAlive() && type != org.bukkit.entity.EntityType.PLAYER && type != org.bukkit.entity.EntityType.ARMOR_STAND) {
                                    if (type.name().toLowerCase().startsWith(input)) {
                                        completions.add(type.name());
                                    }
                                }
                            }
                        } else if (args[2].equalsIgnoreCase("maxpets") || args[2].equalsIgnoreCase("maxdamage")) {
                            completions.add("<number>");
                            completions.add("0");
                            completions.add("5");
                            completions.add("10");
                            completions.add("20");
                        }
                    }
                    break;
            }
        } else if (args.length == 5) {
            // Fifth argument depends on the sub-command
            String subCommand = args[0].toLowerCase();
            String input = args[4].toLowerCase();

            switch (subCommand) {
                case "bind":
                    // Fifth argument could be "public" or color
                    if (!args[3].equalsIgnoreCase("public")) {
                        completions.add("public");
                        completions.addAll(getColorCompletions(input));
                    } else {
                        completions.addAll(getColorCompletions(input));
                    }
                    break;
                case "effect":
                    // Fifth argument is the effect amplifier
                    if (!args[2].equalsIgnoreCase("invincible")) {
                        completions.add("<amplifier>");
                        completions.add("0");
                        completions.add("1");
                        completions.add("2");
                        completions.add("5");
                        completions.add("10");
                    }
                    break;
                case "attribute":
                    // Fifth argument depends on the attribute
                    if (args[2].equalsIgnoreCase("truck") && !args[3].equalsIgnoreCase("seckill")) {
                        completions.add("seckill");
                    }
                    break;
            }
        } else if (args.length == 6) {
            // Sixth argument depends on the sub-command
            String subCommand = args[0].toLowerCase();
            String input = args[5].toLowerCase();

            switch (subCommand) {
                case "bind":
                    // Sixth argument is the color
                    completions.addAll(getColorCompletions(input));
                    break;
            }
        }

        return completions;
    }

    private List<String> getColorCompletions(String input) {
        List<String> completions = new ArrayList<>();

        // Add named colors
        completions.addAll(COLOR_NAMES.stream()
                .filter(color -> color.startsWith(input))
                .collect(Collectors.toList()));

        // Add legacy color codes
        completions.addAll(LEGACY_COLORS.stream()
                .filter(color -> color.toLowerCase().startsWith(input))
                .collect(Collectors.toList()));

        // Add hex color example if starts with &#
        if ("&#".startsWith(input) || input.startsWith("&#")) {
            completions.add("&#RRGGBB");
        }

        return completions;
    }

    private List<String> getOnlinePlayers(String input) {
        List<String> players = new ArrayList<>();
        for (org.bukkit.entity.Player player : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (player.getName().toLowerCase().startsWith(input)) {
                players.add(player.getName());
            }
        }
        return players;
    }

    private List<String> getPetIndexCompletions(String input) {
        List<String> indices = new ArrayList<>();
        
        // Only suggest pet indices if the sender is a player
        if (sender instanceof org.bukkit.entity.Player) {
            org.bukkit.entity.Player player = (org.bukkit.entity.Player) sender;
            
            // Try to get the PetManager from the plugin
            try {
                org.bukkit.plugin.Plugin plugin = org.bukkit.Bukkit.getPluginManager().getPlugin("DrweiPetManager");
                if (plugin != null && plugin instanceof com.petbinder.PetBinder) {
                    com.petbinder.PetBinder petBinder = (com.petbinder.PetBinder) plugin;
                    com.petbinder.managers.PetManager petManager = petBinder.getPetManager();
                    
                    List<org.bukkit.entity.LivingEntity> pets = petManager.getPlayerPets(player);
                    for (int i = 0; i < pets.size(); i++) {
                        String index = String.valueOf(i + 1);
                        if (index.startsWith(input)) {
                            indices.add(index);
                        }
                    }
                }
            } catch (Exception e) {
                // Ignore errors, just return empty list
            }
        }
        
        return indices;
    }

    private List<String> getTeamNames(String input) {
        List<String> teamNames = new ArrayList<>();
        
        try {
            org.bukkit.plugin.Plugin plugin = org.bukkit.Bukkit.getPluginManager().getPlugin("DrweiPetManager");
            if (plugin != null && plugin instanceof com.petbinder.PetBinder) {
                com.petbinder.PetBinder petBinder = (com.petbinder.PetBinder) plugin;
                com.petbinder.managers.TeamManager teamManager = petBinder.getTeamManager();
                
                // Get all teams - we need to access the teams map
                // Since TeamManager doesn't expose a method to get all teams, we'll skip this for now
                // This would require adding a method to TeamManager to expose all team names
            }
        } catch (Exception e) {
            // Ignore errors
        }
        
        return teamNames;
    }
}