package com.actorframework.core.communication;

import com.actorframework.core.actor.ActorRef;
import com.actorframework.core.message.Message;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * Référence vers un acteur distant (dans un autre microservice).
 * Utilise WebClient pour la communication HTTP asynchrone.
 */
@Slf4j
@RequiredArgsConstructor
public class RemoteActorRef implements ActorRef {
    
    private final String serviceName;
    private final String actorPath;
    private final WebClient webClient;
    
    @Override
    public String getPath() {
        return "remote://" + serviceName + actorPath;
    }
    
    @Override
    public void tell(Message message) {
        message.setReceiverPath(getPath());
        
        webClient.post()
            .uri("http://" + serviceName + "/api/actors/message")
            .bodyValue(message)
            .retrieve()
            .bodyToMono(Void.class)
            .timeout(Duration.ofSeconds(5))
            .subscribe(
                result -> log.debug("Message {} sent successfully to remote actor {}", 
                    message.getMessageId(), getPath()),
                error -> log.error("Failed to send message {} to remote actor {}", 
                    message.getMessageId(), getPath(), error)
            );
    }
    
    @Override
    public Object ask(Message message, long timeoutMillis) {
        message.setReceiverPath(getPath());
        message.setRequiresResponse(true);
        
        try {
            return webClient.post()
                .uri("http://" + serviceName + "/api/actors/message")
                .bodyValue(message)
                .retrieve()
                .bodyToMono(Object.class)
                .timeout(Duration.ofMillis(timeoutMillis))
                .block();
        } catch (Exception e) {
            log.error("Error in ask to remote actor {}", getPath(), e);
            return null;
        }
    }
    
    @Override
    public boolean isAvailable() {
        try {
            webClient.get()
                .uri("http://" + serviceName + "/actuator/health")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(2))
                .block();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}

