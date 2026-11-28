package com.tami.pet_daemon;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class PushoverClient {

    private final RestClient http;
    private final String userKey;

    public PushoverClient(
            @Value("${pushover.gateway-url}") String gatewayUrl,
            @Value("${pushover.user-key}") String userKey) {
        this.http = RestClient.builder().baseUrl(gatewayUrl).build();
        this.userKey = userKey;
    }

    public void send(String title, String message, String link) {
        // make a Map with four entries: "title", "message", "user", "url"
        Map<String, String> body = Map.of(
            "title", title,
            "message", message, 
            "user",userKey,
            "url", link
        );
        // POST it to "/1/messages.json", 
        
        try {
        http.post()
            .uri("/1/messages.json")
            .body(body)
            .retrieve()
            .toBodilessEntity();
        } catch (Exception e) {
            System.out.println("Notification failed: " + e.getMessage());
    
        }

    }
}