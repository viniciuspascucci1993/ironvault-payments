package com.ironvault.payments.adapter.in.security;

import com.ironvault.payments.adapter.out.client.ApiKeyValidationClient;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@Slf4j
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    private final ApiKeyValidationClient apiKeyValidationClient;

    public ApiKeyAuthFilter(ApiKeyValidationClient apiKeyValidationClient) {
        this.apiKeyValidationClient = apiKeyValidationClient;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String apiKey = request.getHeader("X-API-Key");

        if (apiKey != null && !apiKey.isBlank()) {
            Optional<UUID> merchantId = apiKeyValidationClient.findMerchantId(apiKey);

            if (merchantId.isEmpty()) {
                log.warn("Invalid API Key attempt");
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.getWriter().write("{\"message\": \"Invalid API Key\"}");
                return;
            }

            // Mesmo atributo que o JwtAuthFilter preenche: daqui para frente tanto faz como a loja entrou
            request.setAttribute("merchantId", merchantId.get().toString());
            var auth = new UsernamePasswordAuthenticationToken("api-key-user", null, List.of());
            SecurityContextHolder.getContext().setAuthentication(auth);
        }

        filterChain.doFilter(request, response);
    }
}
