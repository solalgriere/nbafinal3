package com.nba.game.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;

/**
 * Service pour valider l'existence des équipes
 */
@Slf4j
@Service
public class TeamValidationService {
    
    private final WebClient webClient;
    
    @Value("${team.service.url:http://nba-team-service}")
    private String teamServiceUrl;
    
    public TeamValidationService(WebClient.Builder webClientBuilder) {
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
     * Vérifie si les deux équipes existent
     */
    public boolean bothTeamsExist(String homeTeamId, String awayTeamId) {
        return teamExists(homeTeamId) && teamExists(awayTeamId);
    }
}
