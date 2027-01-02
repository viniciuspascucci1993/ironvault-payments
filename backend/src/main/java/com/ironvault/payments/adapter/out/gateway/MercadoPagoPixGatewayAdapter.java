package com.ironvault.payments.adapter.out.gateway;

import com.ironvault.payments.domain.enums.PaymentStatus;
import com.ironvault.payments.domain.model.PaymentGatewayRequest;
import com.ironvault.payments.domain.model.PaymentGatewayResult;
import com.ironvault.payments.domain.port.out.PaymentGatewayPort;
import com.mercadopago.MercadoPagoConfig;
import com.mercadopago.client.payment.PaymentClient;
import com.mercadopago.client.payment.PaymentCreateRequest;
import com.mercadopago.client.payment.PaymentPayerRequest;
import com.mercadopago.core.MPRequestOptions;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.mercadopago.net.Headers;
import com.mercadopago.net.MPRequest;
import com.mercadopago.net.MPResponse;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
@Primary
@Slf4j
public class MercadoPagoPixGatewayAdapter implements PaymentGatewayPort {

    private static final String IDEMPOTENCY_HEADER = "x-idempotency-key";

    @Value("${app.mercadopago.access-token}")
    private String accessToken;

    @PostConstruct
    public void init() {
        MercadoPagoConfig.setAccessToken(accessToken);
    }

    @Override
    public PaymentGatewayResult process(PaymentGatewayRequest request) {

        var payment = request.getPayment();

        try {
            PaymentCreateRequest createRequest = PaymentCreateRequest.builder()
                    .transactionAmount(payment.getAmount())
                    .description(payment.getDescription() != null
                            ? payment.getDescription()
                            : "IronVault Payment")
                    .paymentMethodId("pix")
                    .payer(PaymentPayerRequest.builder()
                            .email(payment.getPayerEmail())
                            .build())
                    // Comissão zero não é enviada: vira um Pix comum da loja
                    .applicationFee(request.getApplicationFee().signum() > 0 ? request.getApplicationFee() : null)
                    .externalReference(payment.getId().toString())
                    .build();

            MPRequestOptions requestOptions = MPRequestOptions.builder()
                    .accessToken(request.getSellerAccessToken())
                    // Mesma chave em toda tentativa: o Mercado Pago devolve o Pix já criado em vez de criar outro
                    .customHeaders(Map.of(IDEMPOTENCY_HEADER, payment.getId().toString()))
                    .build();

            var response = new PaymentClient(this::sendWithOwnIdempotencyKey).create(createRequest, requestOptions);

            String externalId = String.valueOf(response.getId());
            String qrCode = response.getPointOfInteraction()
                    .getTransactionData().getQrCode();
            String qrCodeBase64 = response.getPointOfInteraction()
                    .getTransactionData().getQrCodeBase64();

            BigDecimal netAmount = response.getTransactionDetails() != null
                    ? response.getTransactionDetails().getNetReceivedAmount()
                    : null;

            log.info("PIX payment created. externalId={} status={}",
                    externalId, response.getStatus());

            return new PaymentGatewayResult(
                    externalId,
                    PaymentStatus.PROCESSING,
                    response.getStatus(),
                    response.getStatusDetail(),
                    null,
                    null,
                    qrCodeBase64,
                    qrCode,
                    netAmount
            );

        } catch (MPApiException apiEx) {
            log.error("MercadoPago API error. Status: {} Response: {}",
                    apiEx.getStatusCode(),
                    apiEx.getApiResponse().getContent());
            throw new RuntimeException("MercadoPago PIX processing failed: " + apiEx.getApiResponse().getContent(), apiEx);

        } catch (Exception ex) {
            log.error("MercadoPago PIX error: {}", ex.getMessage());
            throw new RuntimeException("MercadoPago PIX processing failed: " + ex.getMessage(), ex);
        }

    }

    // O SDK sempre soma uma chave aleatória no POST; ela precisa sair para valer a nossa
    private MPResponse sendWithOwnIdempotencyKey(MPRequest request) throws MPException, MPApiException {
        if (request.getHeaders().containsKey(IDEMPOTENCY_HEADER)) {
            request.getHeaders().remove(Headers.IDEMPOTENCY_KEY);
        }
        return MercadoPagoConfig.getHttpClient().send(request);
    }

    @Override
    public PaymentGatewayResult getPaymentStatus(String externalId, String sellerAccessToken) {
        try {
            var requestOptions = MPRequestOptions.builder()
                    .accessToken(sellerAccessToken)
                    .build();

            var response = new PaymentClient().get(Long.parseLong(externalId), requestOptions);

            PaymentStatus status = switch (response.getStatus()) {
                case "approved" -> PaymentStatus.APPROVED;
                case "rejected", "cancelled" -> PaymentStatus.FAILED;
                default -> PaymentStatus.PROCESSING;
            };

            BigDecimal netAmount = response.getTransactionDetails() != null
                    ? response.getTransactionDetails().getNetReceivedAmount()
                    : null;

            return new PaymentGatewayResult(
                    externalId,
                    status,
                    response.getStatus(),
                    response.getStatusDetail(),
                    null,
                    null,
                    null,
                    null,
                    netAmount
            );

        } catch (Exception ex) {
            log.error("Error fetching payment from MercadoPago. externalId={} error={}", externalId, ex.getMessage());
            throw new RuntimeException("Error fetching payment: " + ex.getMessage(), ex);
        }
    }
}
