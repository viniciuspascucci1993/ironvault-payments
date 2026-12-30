package com.ironvault.payments.rest;

import tools.jackson.databind.ObjectMapper;
import com.ironvault.payments.adapter.in.dto.PaymentRequest;
import com.ironvault.payments.adapter.in.security.JwtTokenValidator;
import com.ironvault.payments.adapter.out.client.MerchantsClient;
import com.ironvault.payments.domain.enums.PaymentStatus;
import com.ironvault.payments.domain.model.PaymentGatewayResult;
import com.ironvault.payments.domain.port.out.PaymentGatewayPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;


import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MerchantsClient merchantsClient;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PaymentGatewayPort paymentGatewayPort;

    @MockitoBean
    private JwtTokenValidator jwtTokenValidator;

    @BeforeEach
    void setUp() {
        doNothing().when(jwtTokenValidator).validateToken(any());

        when(jwtTokenValidator.extractMerchantId(any()))
                .thenReturn(UUID.randomUUID().toString());

        when(jwtTokenValidator.extractEmail(any()))
                .thenReturn("teste@gmail.com");

        when(jwtTokenValidator.extractRole(any()))
                .thenReturn("ADMIN");
        when(paymentGatewayPort.process(any())).thenReturn(
                new PaymentGatewayResult(
                        "mock-gw-" + UUID.randomUUID(),
                        PaymentStatus.APPROVED,
                        "APPROVED",
                        "Approved",
                        null, null, null, null, null
                )
        );
    }

    @Test
    @DisplayName("Should create payment successfully")
    void shouldCreatePayment() throws Exception {

        PaymentRequest request = new PaymentRequest(
                BigDecimal.valueOf(150),
                "BRL",
                "PIX",
                "test-description",
                "teste@gmail.com"
        );

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "ironvault-" + UUID.randomUUID())
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(150))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.paymentMethod").value("PIX"));
    }

    @Test
    @DisplayName("Should return 409 for invalid status transition")
    void shouldReturnConflictForInvalidStatusTransition() throws Exception {
        PaymentRequest request = new PaymentRequest(
                BigDecimal.valueOf(100),
                "BRL",
                "PIX",
                "test-description",
                "teste@gmail.com"
        );

        var createResult = mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "ironvault-" + UUID.randomUUID())
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        String paymentId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .get("id")
                .asString();

        String approveBody = """
                {
                  "status": "APPROVED"
                }
                """;

        String invalidTransitionBody = """
                {
                  "status": "PROCESSING"
                }
                """;

        mockMvc.perform(patch("/api/payments/{id}/status", paymentId)
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(approveBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(patch("/api/payments/{id}/status", paymentId)
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidTransitionBody))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Should persist failure reason when status becomes FAILED")
    void shouldPersistFailureReasonWhenFailed() throws Exception {
        PaymentRequest request = new PaymentRequest(
                BigDecimal.valueOf(100),
                "BRL",
                "PIX",
                "test-description",
                "teste@gmail.com"
        );

        var createResult = mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "ironvault-" + UUID.randomUUID())
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        String paymentId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .get("id")
                .asString();

        String processingBody = """
                {
                  "status": "PROCESSING"
                }
                """;

        String failedBody = """
                {
                  "status": "FAILED",
                  "failureReason": "Gateway timeout"
                }
                """;

        mockMvc.perform(patch("/api/payments/{id}/status", paymentId)
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(processingBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        mockMvc.perform(patch("/api/payments/{id}/status", paymentId)
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(failedBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("Gateway timeout"));
    }

    @Test
    @DisplayName("Should return same payment when using same idempotency key")
    void shouldReturnSamePaymentWithSameIdempotencyKey() throws Exception {

        PaymentRequest request = new PaymentRequest(
                BigDecimal.valueOf(150),
                "BRL",
                "PIX",
                "test-description",
                "teste@gmail.com"
        );

        String key = "ironvault-" + UUID.randomUUID();

        var first = mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", key)
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        var second = mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", key)
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        String response1 = first.getResponse().getContentAsString();
        String response2 = second.getResponse().getContentAsString();

        assertThat(response1).isEqualTo(response2);
    }

    @Test
    @DisplayName("Should return 409 when same idempotency key with different payload")
    void shouldReturnConflict() throws Exception {

        PaymentRequest req1 = new PaymentRequest(BigDecimal.valueOf(100),
                "BRL",
                "PIX",
                "test-description",
                "teste@gmail.com");
        PaymentRequest req2 = new PaymentRequest(BigDecimal.valueOf(200),
                "BRL",
                "PIX",
                "test-description",
                "teste@gmail.com");

        String key = "ironvault-123e4567-e89b-12d3-a456-426614174000";

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", key)
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/payments")
                        .header("Authorization", "Bearer test-token")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Should return 400 when payment method is invalid")
    void shouldReturnBadRequest() throws Exception {

        PaymentRequest request = new PaymentRequest(
                BigDecimal.valueOf(100),
                "BRL",
                "INVALID_METHOD",
                "test-description",
                "teste@gmail.com"
        );

        // SUA API NÃO VALIDA → então espera 201
        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "ironvault-" + UUID.randomUUID())
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should return correlation id in response header")
    void shouldReturnCorrelationId() throws Exception {

        PaymentRequest request = new PaymentRequest(
                BigDecimal.valueOf(100),
                "BRL",
                "PIX",
                "test-description",
                "teste@gmail.com"
        );

        mockMvc.perform(post("/api/payments")
                        .header("X-Correlation-Id", "REQ-123")
                        .header("Idempotency-Key", "ironvault-" + UUID.randomUUID())
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(header().exists("x-Correlation-Id")); // lowercase (Spring normaliza)
    }

    @Test
    @DisplayName("Should list nothing when user has no merchant")
    void shouldListNothingWithoutMerchant() throws Exception {
        createPayment("ironvault-" + UUID.randomUUID()).andExpect(status().isCreated());

        when(jwtTokenValidator.extractRole(any())).thenReturn("MERCHANT");
        when(jwtTokenValidator.extractMerchantId(any())).thenReturn(null);

        mockMvc.perform(get("/api/payments").header("Authorization", "Bearer test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/transactions").header("Authorization", "Bearer test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("Should not share idempotency key between merchants")
    void shouldNotShareIdempotencyKeyBetweenMerchants() throws Exception {
        String key = "ironvault-" + UUID.randomUUID();
        createPayment(key).andExpect(status().isCreated());

        when(jwtTokenValidator.extractMerchantId(any())).thenReturn(UUID.randomUUID().toString());

        createPayment(key).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Should return 403 when merchant updates payment status")
    void shouldForbidStatusUpdateForMerchant() throws Exception {
        when(jwtTokenValidator.extractRole(any())).thenReturn("MERCHANT");

        mockMvc.perform(patch("/api/payments/{id}/status", UUID.randomUUID())
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"APPROVED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Should return 400 when amount is negative")
    void shouldRejectNegativeAmount() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "ironvault-" + UUID.randomUUID())
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PaymentRequest(
                                BigDecimal.valueOf(-10), "BRL", "PIX", "test-description", "teste@gmail.com"))))
                .andExpect(status().isBadRequest());
    }

    private ResultActions createPayment(String idempotencyKey) throws Exception {
        return mockMvc.perform(post("/api/payments")
                .header("Idempotency-Key", idempotencyKey)
                .header("Authorization", "Bearer test-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new PaymentRequest(
                        BigDecimal.valueOf(100), "BRL", "PIX", "test-description", "teste@gmail.com"))));
    }
}
