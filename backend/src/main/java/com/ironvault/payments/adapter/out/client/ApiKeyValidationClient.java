package com.ironvault.payments.adapter.out.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@Slf4j
public class ApiKeyValidationClient {

    private final WebClient webClient;
    private final String internalApiKey;

    public ApiKeyValidationClient(
            @Value("${app.auth.url}") String authUrl,
            @Value("${app.auth.internal-api-key}") String internalApiKey) {
        this.webClient = WebClient.builder().baseUrl(authUrl).build();
        this.internalApiKey = internalApiKey;
    }

    /** Pergunta ao auth de qual lojista é a chave. Vazio quando ela não vale. */
    public Optional<UUID> findMerchantId(String apiKey) {
        try {
            var response = webClient.get()
                    .uri("/api/keys/validate")
                    .header("X-Internal-Key", internalApiKey)
                    .header("X-API-Key", apiKey)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            if (response == null || !Boolean.TRUE.equals(response.get("valid"))) {
                return Optional.empty();
            }

            return Optional.of(UUID.fromString((String) response.get("merchantId")));
        } catch (Exception ex) {
            log.error("Error validating API key: {}", ex.getMessage());
            return Optional.empty();
        }
    }
}
