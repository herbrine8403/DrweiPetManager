package com.petbinder.managers;

import com.petbinder.PetBinder;
import org.bukkit.entity.LivingEntity;

import java.util.*;

public class TeamManager {

    private final PetBinder plugin;
    private final Map<String, PetTeam> teams; // Team name -> PetTeam
    private final Map<UUID, String> playerTeams; // Player UUID -> Team name

    public TeamManager(PetBinder plugin) {
        this.plugin = plugin;
        this.teams = new HashMap<>();
        this.playerTeams = new HashMap<>();
    }

    /**
     * Creates a new pet team
     */
    public boolean createTeam(String teamName, UUID owner) {
        if (teams.containsKey(teamName)) {
            return false;
        }

        PetTeam team = new PetTeam(teamName, owner);
        teams.put(teamName, team);
        return true;
    }

    /**
     * Adds a player to a team
     */
    public boolean addPlayerToTeam(String teamName, UUID player) {
        PetTeam team = teams.get(teamName);
        if (team == null) {
            return false;
        }

        // Remove from current team if any
        String currentTeam = playerTeams.get(player);
        if (currentTeam != null) {
            removePlayerFromTeam(currentTeam, player);
        }

        team.addMember(player);
        playerTeams.put(player, teamName);
        return true;
    }

    /**
     * Removes a player from a team
     */
    public boolean removePlayerFromTeam(String teamName, UUID player) {
        PetTeam team = teams.get(teamName);
        if (team == null) {
            return false;
        }

        team.removeMember(player);
        playerTeams.remove(player);
        return true;
    }

    /**
     * Gets a player's team
     */
    public PetTeam getPlayerTeam(UUID player) {
        String teamName = playerTeams.get(player);
        if (teamName == null) {
            return null;
        }
        return teams.get(teamName);
    }

    /**
     * Gets a team by name
     */
    public PetTeam getTeam(String teamName) {
        return teams.get(teamName);
    }

    /**
     * Gets all teams
     */
    public Collection<PetTeam> getAllTeams() {
        return teams.values();
    }

    /**
     * Adds a pet to a team
     */
    public boolean addPetToTeam(String teamName, LivingEntity pet) {
        PetTeam team = teams.get(teamName);
        if (team == null) {
            return false;
        }

        team.addPet(pet.getUniqueId());
        return true;
    }

    /**
     * Removes a pet from a team
     */
    public boolean removePetFromTeam(String teamName, LivingEntity pet) {
        PetTeam team = teams.get(teamName);
        if (team == null) {
            return false;
        }

        team.removePet(pet.getUniqueId());
        return true;
    }

    /**
     * Checks if a pet is in a team
     */
    public boolean isPetInTeam(LivingEntity pet) {
        for (PetTeam team : teams.values()) {
            if (team.hasPet(pet.getUniqueId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Gets a pet's team
     */
    public PetTeam getPetTeam(LivingEntity pet) {
        for (PetTeam team : teams.values()) {
            if (team.hasPet(pet.getUniqueId())) {
                return team;
            }
        }
        return null;
    }

    /**
     * Deletes a team
     */
    public boolean deleteTeam(String teamName) {
        PetTeam team = teams.remove(teamName);
        if (team == null) {
            return false;
        }

        // Remove all players from this team
        for (UUID member : team.getMembers()) {
            playerTeams.remove(member);
        }

        return true;
    }

    /**
     * Inner class representing a pet team
     */
    public static class PetTeam {
        private final String name;
        private final UUID owner;
        private final Set<UUID> members;
        private final Set<UUID> pets;
        private final Date createdAt;

        public PetTeam(String name, UUID owner) {
            this.name = name;
            this.owner = owner;
            this.members = new HashSet<>();
            this.pets = new HashSet<>();
            this.createdAt = new Date();
            this.members.add(owner); // Owner is automatically a member
        }

        public String getName() {
            return name;
        }

        public UUID getOwner() {
            return owner;
        }

        public Set<UUID> getMembers() {
            return members;
        }

        public Set<UUID> getPets() {
            return pets;
        }

        public Date getCreatedAt() {
            return createdAt;
        }

        public void addMember(UUID player) {
            members.add(player);
        }

        public void removeMember(UUID player) {
            members.remove(player);
        }

        public void addPet(UUID pet) {
            pets.add(pet);
        }

        public void removePet(UUID pet) {
            pets.remove(pet);
        }

        public boolean hasMember(UUID player) {
            return members.contains(player);
        }

        public boolean hasPet(UUID pet) {
            return pets.contains(pet);
        }
    }
}