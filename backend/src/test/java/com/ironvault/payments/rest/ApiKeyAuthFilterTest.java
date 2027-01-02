package com.ironvault.payments.rest;

import com.ironvault.payments.adapter.in.security.ApiKeyAuthFilter;
import com.ironvault.payments.adapter.out.client.ApiKeyValidationClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApiKeyAuthFilterTest {

    private final ApiKeyValidationClient client = mock(ApiKeyValidationClient.class);
    private final ApiKeyAuthFilter filter = new ApiKeyAuthFilter(client);
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockFilterChain chain = new MockFilterChain();

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void chaveValidaIdentificaOLojista() throws Exception {
        UUID merchantId = UUID.randomUUID();
        request.addHeader("X-API-Key", "iv_live_valida");
        when(client.findMerchantId("iv_live_valida")).thenReturn(Optional.of(merchantId));

        filter.doFilter(request, response, chain);

        assertThat(request.getAttribute("merchantId")).isEqualTo(merchantId.toString());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void chaveInvalidaParaNoFiltro() throws Exception {
        request.addHeader("X-API-Key", "iv_live_invalida");
        when(client.findMerchantId("iv_live_invalida")).thenReturn(Optional.empty());

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNull();
    }
}