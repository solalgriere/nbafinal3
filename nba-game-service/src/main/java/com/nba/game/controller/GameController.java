package com.nba.game.controller;

import com.actorframework.core.actor.ActorRef;
import com.actorframework.core.actor.ActorSystem;
import com.actorframework.core.communication.ActorRegistry;
import com.actorframework.core.message.Message;
import com.nba.game.actor.ScoreboardActor;
import com.nba.game.model.Game;
import com.nba.game.service.TeamValidationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/games")
@RequiredArgsConstructor
public class GameController {
    
    private final ActorSystem actorSystem;
    private final ActorRegistry actorRegistry;
    private final TeamValidationService teamValidationService;
    
    @PostMapping("/create")
    public ResponseEntity<Map<String, Object>> createGame(@RequestBody Game game) {
        // Valider que les deux équipes existent
        if (!teamValidationService.bothTeamsExist(game.getHomeTeamId(), game.getAwayTeamId())) {
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("error", "One or both teams do not exist");
            
            boolean homeExists = teamValidationService.teamExists(game.getHomeTeamId());
            boolean awayExists = teamValidationService.teamExists(game.getAwayTeamId());
            
            StringBuilder message = new StringBuilder("Les équipes suivantes n'existent pas : ");
            if (!homeExists) {
                message.append(game.getHomeTeamId()).append(" (domicile)");
            }
            if (!awayExists) {
                if (!homeExists) message.append(", ");
                message.append(game.getAwayTeamId()).append(" (visiteur)");
            }
            
            errorResponse.put("message", message.toString());
            errorResponse.put("homeTeamExists", homeExists);
            errorResponse.put("awayTeamExists", awayExists);
            
            return ResponseEntity.badRequest().body(errorResponse);
        }
        
        String actorId = "scoreboard-" + game.getId();
        ScoreboardActor actor = new ScoreboardActor(actorId, game, actorRegistry);
        ActorRef actorRef = actorSystem.createActor(actor);
        actorRegistry.registerLocalActor(actor.getActorPath(), actorRef);
        
        Map<String, Object> response = new HashMap<>();
        response.put("actorId", actorId);
        response.put("path", actor.getActorPath());
        response.put("game", game);
        return ResponseEntity.ok(response);
    }
    
    @PostMapping("/{gameId}/start")
    public ResponseEntity<String> startGame(@PathVariable String gameId) {
        ActorRef actorRef = actorRegistry.resolveActor("/user/ScoreboardActor/scoreboard-" + gameId);
        if (actorRef == null) {
            return ResponseEntity.notFound().build();
        }
        
        Message message = new Message("START_GAME", null, true);
        Object response = actorRef.ask(message, 5000);
        return ResponseEntity.ok(response.toString());
    }
    
    @GetMapping("/{gameId}/score")
    public ResponseEntity<Object> getScore(@PathVariable String gameId) {
        ActorRef actorRef = actorRegistry.resolveActor("/user/ScoreboardActor/scoreboard-" + gameId);
        if (actorRef == null) {
            return ResponseEntity.notFound().build();
        }
        
        Message message = new Message("GET_SCORE", null, true);
        Object response = actorRef.ask(message, 5000);
        return ResponseEntity.ok(response);
    }
    
    @PostMapping("/{gameId}/action")
    public ResponseEntity<String> recordAction(
            @PathVariable String gameId,
            @RequestBody Map<String, Object> action) {
        
        ActorRef actorRef = actorRegistry.resolveActor("/user/ScoreboardActor/scoreboard-" + gameId);
        if (actorRef == null) {
            return ResponseEntity.notFound().build();
        }
        
        Message message = new Message("PLAYER_ACTION", action, false);
        actorRef.tell(message);
        return ResponseEntity.accepted().body("Action recorded");
    }
    
    @PostMapping("/{gameId}/update-player-stats")
    public ResponseEntity<String> updatePlayerStats(
            @PathVariable String gameId,
            @RequestBody Map<String, Object> statsUpdate) {
        
        String playerId = (String) statsUpdate.get("playerId");
        if (playerId == null) {
            return ResponseEntity.badRequest().body("playerId is required");
        }
        
        // Envoyer la mise à jour directement au joueur
        ActorRef playerRef = actorRegistry.resolveActor(
            "/nba-player-service/user/PlayerActor/player-" + playerId);
        
        if (playerRef == null) {
            return ResponseEntity.notFound().body("Player not found: " + playerId);
        }
        
        Map<String, Object> updatePayload = new HashMap<>();
        if (statsUpdate.containsKey("points")) {
            updatePayload.put("points", statsUpdate.get("points"));
        }
        if (statsUpdate.containsKey("rebounds")) {
            updatePayload.put("rebounds", statsUpdate.get("rebounds"));
        }
        if (statsUpdate.containsKey("assists")) {
            updatePayload.put("assists", statsUpdate.get("assists"));
        }
        if (statsUpdate.containsKey("steals")) {
            updatePayload.put("steals", statsUpdate.get("steals"));
        }
        if (statsUpdate.containsKey("blocks")) {
            updatePayload.put("blocks", statsUpdate.get("blocks"));
        }
        
        Message message = new Message("UPDATE_STATS", updatePayload, false);
        playerRef.tell(message);
        
        return ResponseEntity.accepted().body("Player stats updated");
    }
    
    @PostMapping("/{gameId}/end")
    public ResponseEntity<String> endGame(@PathVariable String gameId) {
        ActorRef actorRef = actorRegistry.resolveActor("/user/ScoreboardActor/scoreboard-" + gameId);
        if (actorRef == null) {
            return ResponseEntity.notFound().build();
        }
        
        Message message = new Message("END_GAME", null, true);
        Object response = actorRef.ask(message, 5000);
        return ResponseEntity.ok(response.toString());
    }
}

