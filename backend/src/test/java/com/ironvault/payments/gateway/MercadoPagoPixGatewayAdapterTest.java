package com.ironvault.payments.gateway;

import com.ironvault.payments.adapter.out.gateway.MercadoPagoPixGatewayAdapter;
import com.ironvault.payments.domain.enums.PaymentMethod;
import com.ironvault.payments.domain.enums.PaymentStatus;
import com.ironvault.payments.domain.model.Payment;
import com.ironvault.payments.domain.model.PaymentGatewayRequest;
import com.mercadopago.MercadoPagoConfig;
import com.mercadopago.net.MPRequest;
import com.mercadopago.net.MPResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MercadoPagoPixGatewayAdapterTest {

    private static final String RESPONSE = """
            {
              "id": 123,
              "status": "approved",
              "status_detail": "accredited",
              "transaction_details": {"net_received_amount": 147.75},
              "point_of_interaction": {"transaction_data": {"qr_code": "copia", "qr_code_base64": "img"}}
            }
            """;

    private final List<MPRequest> requests = new ArrayList<>();
    private final MercadoPagoPixGatewayAdapter adapter = new MercadoPagoPixGatewayAdapter();

    @BeforeEach
    void setUp() {
        MercadoPagoConfig.setAccessToken("TEST-platform");
        MercadoPagoConfig.setHttpClient(request -> {
            requests.add(request);
            return new MPResponse(201, Map.of(), RESPONSE);
        });
    }

    @AfterEach
    void tearDown() {
        MercadoPagoConfig.setHttpClient(null);
    }

    @Test
    @DisplayName("Should send only our idempotency key, the same on every attempt")
    void shouldSendOwnIdempotencyKey() {
        Payment payment = payment();
        PaymentGatewayRequest request =
                new PaymentGatewayRequest(payment, "TEST-seller", new BigDecimal("2.25"));

        adapter.process(request);
        adapter.process(request);

        assertThat(requests).hasSize(2).allSatisfy(sent -> {
            List<String> keys = sent.getHeaders().entrySet().stream()
                    .filter(h -> h.getKey().equalsIgnoreCase("x-idempotency-key"))
                    .map(Map.Entry::getValue)
                    .toList();
            assertThat(keys).containsExactly(payment.getId().toString());
            assertThat(sent.getHeaders()).containsEntry("Authorization", "Bearer TEST-seller");
        });
    }

    @Test
    @DisplayName("Should query payment status with seller token")
    void shouldQueryStatusWithSellerToken() {
        var result = adapter.getPaymentStatus("123", "TEST-seller");

        assertThat(result.getStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(result.getNetAmount()).isEqualByComparingTo("147.75");
        assertThat(requests).singleElement().satisfies(sent ->
                assertThat(sent.getHeaders()).containsEntry("Authorization", "Bearer TEST-seller"));
    }

    @Test
    @DisplayName("Should not send application_fee when commission is zero")
    void shouldNotSendZeroFee() {
        adapter.process(new PaymentGatewayRequest(payment(), "TEST-seller", new BigDecimal("2.25")));
        adapter.process(new PaymentGatewayRequest(payment(), "TEST-seller", new BigDecimal("0.00")));

        assertThat(requests.get(0).getPayload().has("application_fee")).isTrue();
        assertThat(requests.get(1).getPayload().has("application_fee")).isFalse();
    }

    private Payment payment() {
        return new Payment(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("150.00"), "BRL",
                PaymentStatus.PROCESSING, PaymentMethod.PIX, "teste", "teste@gmail.com",
                null, null, null, null, null, null, null, Instant.now(), Instant.now());
    }
}
