package com.nba.player.service;

import com.nba.team.model.Team;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Service pour communiquer avec le Team Service
 */
@Slf4j
@Service
public class TeamCommunicationService {
    
    private final WebClient webClient;
    
    @Value("${team.service.url:http://nba-team-service}")
    private String teamServiceUrl;
    
    public TeamCommunicationService(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.build();
    }
    
    /**
     * Vérifie si une équipe existe
     */
    public boolean teamExists(String teamId) {
        try {
            Map<String, Boolean> response = webClient.get()
                .uri(teamServiceUrl + "/api/teams/{teamId}/exists", teamId)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofSeconds(3))
                .block();
            
            return response != null && Boolean.TRUE.equals(response.get("exists"));
        } catch (Exception e) {
            log.warn("Error checking if team exists: {}", teamId, e);
            return false;
        }
    }
    
    /**
     * Crée une équipe automatiquement
     */
    public Team createTeam(String teamId, String teamName) {
        try {
            Team team = new Team();
            team.setId(teamId);
            team.setName(teamName != null ? teamName : teamId);
            team.setCity("Unknown");
            team.setCoachId("coach-" + teamId);
            team.setWins(0);
            team.setLosses(0);
            
            Map<String, Object> response = webClient.post()
                .uri(teamServiceUrl + "/api/teams/create")
                .bodyValue(team)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofSeconds(5))
                .block();
            
            if (response != null && response.containsKey("team")) {
                log.info("✅ Team {} created automatically", teamId);
                return team;
            }
        } catch (Exception e) {
            log.error("Error creating team automatically: {}", teamId, e);
        }
        return null;
    }
    
    /**
     * Ajoute un joueur à une équipe
     */
    public void addPlayerToTeam(String teamId, String playerId) {
        try {
            Map<String, String> requestBody = new HashMap<>();
            requestBody.put("playerId", playerId);
            
            Map<String, Object> response = webClient.post()
                .uri(teamServiceUrl + "/api/teams/{teamId}/add-player", teamId)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofSeconds(3))
                .block();
            
            if (response != null) {
                log.info("✅ Player {} added to team {}", playerId, teamId);
            }
        } catch (Exception e) {
            log.warn("Error adding player to team: {}", e.getMessage());
        }
    }
}
