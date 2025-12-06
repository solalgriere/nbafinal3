package com.nba.game.actor;

import com.actorframework.core.actor.AbstractActor;
import com.actorframework.core.actor.ActorRef;
import com.actorframework.core.communication.ActorRegistry;
import com.actorframework.core.message.Message;
import com.nba.game.model.Game;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Acteur représentant le tableau de score d'un match NBA.
 * Met à jour le score, gère le chronomètre et diffuse les mises à jour.
 */
@Slf4j
@Getter
@Setter
public class ScoreboardActor extends AbstractActor {
    
    private Game game;
    private ActorRegistry actorRegistry;
    private ScheduledExecutorService timer;
    private boolean gameRunning = false;
    
    public ScoreboardActor(String actorId) {
        super(actorId);
    }
    
    public ScoreboardActor(String actorId, Game game, ActorRegistry actorRegistry) {
        super(actorId);
        this.game = game;
        this.actorRegistry = actorRegistry;
        this.timer = new ScheduledThreadPoolExecutor(1);
    }
    
    @Override
    protected Object onReceive(Message message) {
        String messageType = message.getMessageType();
        
        switch (messageType) {
            case "START_GAME":
                return startGame();
                
            case "STOP_GAME":
                return stopGame();
                
            case "UPDATE_SCORE":
                return updateScore((Map<String, Object>) message.getPayload());
                
            case "GET_SCORE":
                return getScore();
                
            case "GET_GAME_STATUS":
                return getGameStatus();
                
            case "PLAYER_ACTION":
                return handlePlayerAction((Map<String, Object>) message.getPayload());
                
            case "END_QUARTER":
                return endQuarter();
                
            case "END_GAME":
                return endGame();
                
            default:
                log.warn("Unknown message type: {}", messageType);
                return null;
        }
    }
    
    @Override
    public void postStop() {
        super.postStop();
        if (timer != null) {
            timer.shutdown();
        }
    }
    
    private String startGame() {
        if (gameRunning) {
            return "Game already running";
        }
        
        game.setStatus("IN_PROGRESS");
        gameRunning = true;
        
        // Récupérer les joueurs des équipes et les faire rejoindre le match
        addPlayersToGame();
        
        // Démarrer le chronomètre
        timer.scheduleAtFixedRate(() -> {
            if (gameRunning && game.getTimeRemaining() > 0) {
                game.setTimeRemaining(game.getTimeRemaining() - 1);
                
                // Fin du quart-temps
                if (game.getTimeRemaining() == 0) {
                    endQuarter();
                }
            }
        }, 1, 1, TimeUnit.SECONDS);
        
        log.info("Game {} started", game.getId());
        return "Game started";
    }
    
    /**
     * Récupère les joueurs actifs des équipes via les CoachActors et les fait rejoindre le match
     */
    private void addPlayersToGame() {
        try {
            // Récupérer les joueurs de l'équipe à domicile
            ActorRef homeCoachRef = actorRegistry.resolveActor(
                "/nba-team-service/user/CoachActor/coach-" + game.getHomeTeamId());
            
            if (homeCoachRef != null) {
                Message getPlayersMessage = new Message("GET_ACTIVE_PLAYERS", null, true);
                Object homePlayersResponse = homeCoachRef.ask(getPlayersMessage, 3000);
                
                if (homePlayersResponse instanceof List) {
                    @SuppressWarnings("unchecked")
                    List<String> homePlayerIds = (List<String>) homePlayersResponse;
                    for (String playerId : homePlayerIds) {
                        joinPlayerToGame(playerId);
                    }
                    log.info("Added {} home players to game {}", homePlayerIds.size(), game.getId());
                }
            } else {
                log.warn("Home coach not found for team: {}", game.getHomeTeamId());
            }
            
            // Récupérer les joueurs de l'équipe visiteuse
            ActorRef awayCoachRef = actorRegistry.resolveActor(
                "/nba-team-service/user/CoachActor/coach-" + game.getAwayTeamId());
            
            if (awayCoachRef != null) {
                Message getPlayersMessage = new Message("GET_ACTIVE_PLAYERS", null, true);
                Object awayPlayersResponse = awayCoachRef.ask(getPlayersMessage, 3000);
                
                if (awayPlayersResponse instanceof List) {
                    @SuppressWarnings("unchecked")
                    List<String> awayPlayerIds = (List<String>) awayPlayersResponse;
                    for (String playerId : awayPlayerIds) {
                        joinPlayerToGame(playerId);
                    }
                    log.info("Added {} away players to game {}", awayPlayerIds.size(), game.getId());
                }
            } else {
                log.warn("Away coach not found for team: {}", game.getAwayTeamId());
            }
        } catch (Exception e) {
            log.error("Error adding players to game: {}", game.getId(), e);
        }
    }
    
    /**
     * Fait rejoindre un joueur au match en lui envoyant un message JOIN_GAME
     */
    private void joinPlayerToGame(String playerId) {
        try {
            ActorRef playerRef = actorRegistry.resolveActor(
                "/nba-player-service/user/PlayerActor/player-" + playerId);
            
            if (playerRef != null) {
                Message joinMessage = new Message("JOIN_GAME", null, false);
                playerRef.tell(joinMessage);
                log.debug("Sent JOIN_GAME message to player: {}", playerId);
            } else {
                log.warn("Player actor not found: player-{}", playerId);
            }
        } catch (Exception e) {
            log.error("Error joining player {} to game: {}", playerId, e.getMessage());
        }
    }
    
    private String stopGame() {
        gameRunning = false;
        game.setStatus("FINISHED");
        log.info("Game {} stopped. Final score: {} - {}", 
                 game.getId(), game.getHomeScore(), game.getAwayScore());
        return "Game stopped";
    }
    
    private Map<String, Object> getScore() {
        Map<String, Object> score = new HashMap<>();
        score.put("gameId", game.getId());
        score.put("homeScore", game.getHomeScore());
        score.put("awayScore", game.getAwayScore());
        score.put("quarter", game.getQuarter());
        score.put("timeRemaining", game.getTimeRemaining());
        score.put("status", game.getStatus());
        return score;
    }
    
    private Map<String, Object> getGameStatus() {
        Map<String, Object> status = new HashMap<>();
        status.put("game", game);
        status.put("running", gameRunning);
        return status;
    }
    
    private String updateScore(Map<String, Object> update) {
        String team = (String) update.get("team");
        int points = (Integer) update.get("points");
        
        if ("HOME".equals(team)) {
            game.setHomeScore(game.getHomeScore() + points);
        } else if ("AWAY".equals(team)) {
            game.setAwayScore(game.getAwayScore() + points);
        }
        
        log.info("Score updated: {} - {} (Game: {})", 
                 game.getHomeScore(), game.getAwayScore(), game.getId());
        return "Score updated";
    }
    
    private String handlePlayerAction(Map<String, Object> action) {
        String playerId = (String) action.get("playerId");
        String actionType = (String) action.get("action");
        String team = (String) action.get("team");
        
        if (playerId == null || playerId.isEmpty()) {
            log.warn("Player action received without playerId, action: {}", actionType);
        } else {
            // Notifier le joueur via le service Player
            String playerPath = "/nba-player-service/user/PlayerActor/player-" + playerId;
            ActorRef playerRef = actorRegistry.resolveActor(playerPath);
            
            if (playerRef != null) {
                // Créer un payload avec l'action et les points si c'est un panier
                Map<String, Object> actionPayload = new HashMap<>();
                actionPayload.put("action", actionType);
                if ("SCORE".equals(actionType) && action.containsKey("points")) {
                    actionPayload.put("points", action.get("points"));
                }
                
                try {
                    Message playerMessage = new Message("PERFORM_ACTION", actionPayload, false);
                    playerRef.tell(playerMessage);
                    log.info("✅ Sent PERFORM_ACTION message to player {}: action={}, points={}", 
                             playerId, actionType, actionPayload.getOrDefault("points", "N/A"));
                } catch (Exception e) {
                    log.error("❌ Error sending message to player {}: {}", playerId, e.getMessage(), e);
                }
            } else {
                log.error("❌ Could not resolve player actor at path: {}. Player may not exist or service unavailable.", playerPath);
                // Continuer quand même pour mettre à jour le score
            }
        }
        
        // Mettre à jour le score si c'est un panier
        if ("SCORE".equals(actionType)) {
            int points = action.containsKey("points") ? (Integer) action.get("points") : 2;
            Map<String, Object> scoreUpdate = new HashMap<>();
            scoreUpdate.put("team", team);
            scoreUpdate.put("points", points);
            updateScore(scoreUpdate);
        }
        
        return "Action processed";
    }
    
    private String endQuarter() {
        game.setQuarter(game.getQuarter() + 1);
        
        if (game.getQuarter() > 4) {
            return endGame();
        } else {
            game.setTimeRemaining(720); // 12 minutes
            log.info("Quarter {} ended. Score: {} - {}", 
                     game.getQuarter() - 1, game.getHomeScore(), game.getAwayScore());
            return "Quarter ended, starting quarter " + game.getQuarter();
        }
    }
    
    /**
     * Termine le match et met à jour les victoires/défaites des équipes
     */
    private String endGame() {
        if (!gameRunning && "FINISHED".equals(game.getStatus())) {
            return "Game already finished";
        }
        
        gameRunning = false;
        game.setStatus("FINISHED");
        
        // Déterminer le gagnant et mettre à jour les victoires/défaites
        String winnerTeamId;
        String loserTeamId;
        
        if (game.getHomeScore() > game.getAwayScore()) {
            winnerTeamId = game.getHomeTeamId();
            loserTeamId = game.getAwayTeamId();
        } else if (game.getAwayScore() > game.getHomeScore()) {
            winnerTeamId = game.getAwayTeamId();
            loserTeamId = game.getHomeTeamId();
        } else {
            // Match nul (rare en NBA mais possible)
            log.info("Game {} ended in a tie: {} - {}", 
                     game.getId(), game.getHomeScore(), game.getAwayScore());
            return "Game finished in a tie: " + game.getHomeScore() + " - " + game.getAwayScore();
        }
        
        // Mettre à jour les victoires/défaites via le service Team
        updateTeamRecord(winnerTeamId, true);  // Victoire
        updateTeamRecord(loserTeamId, false); // Défaite
        
        log.info("Game {} finished. Final score: {} - {}. Winner: {}", 
                 game.getId(), game.getHomeScore(), game.getAwayScore(), winnerTeamId);
        
        return String.format("Game finished. Final score: %d - %d. Winner: %s", 
                            game.getHomeScore(), game.getAwayScore(), winnerTeamId);
    }
    
    /**
     * Met à jour le record victoires/défaites d'une équipe via HTTP
     */
    private void updateTeamRecord(String teamId, boolean isWin) {
        try {
            // Utiliser WebClient pour appeler directement l'endpoint REST du TeamService
            org.springframework.web.reactive.function.client.WebClient webClient = 
                org.springframework.web.reactive.function.client.WebClient.builder().build();
            
            Map<String, Boolean> requestBody = new HashMap<>();
            requestBody.put("isWin", isWin);
            
            webClient.post()
                .uri("http://nba-team-service/api/teams/{teamId}/update-record", teamId)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(java.time.Duration.ofSeconds(5))
                .subscribe(
                    result -> log.info("✅ Team {} record updated: {}", teamId, isWin ? "WIN" : "LOSS"),
                    error -> log.error("❌ Error updating team record for {}: {}", teamId, error.getMessage())
                );
        } catch (Exception e) {
            log.error("Error updating team record for team: {}", teamId, e);
        }
    }
}

