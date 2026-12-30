package com.ironvault.payments.application;

import com.ironvault.payments.domain.enums.PaymentStatus;
import com.ironvault.payments.domain.model.Payment;
import com.ironvault.payments.domain.port.in.webhook.HandleMercadoPagoWebhookUseCase;
import com.ironvault.payments.domain.port.out.PaymentRepositoryPort;
import com.ironvault.payments.domain.port.out.WebhookEventRepositoryPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

/*
 * O aviso só diz que algo mudou. O status vem sempre de uma consulta ao Mercado Pago,
 * então um aviso falso não consegue aprovar pagamento.
 */
@Service
@Slf4j
public class HandleMercadoPagoWebhookService implements HandleMercadoPagoWebhookUseCase {

    private final PaymentRepositoryPort paymentRepositoryPort;
    private final WebhookEventRepositoryPort webhookEventRepositoryPort;
    private final PaymentConfirmationService paymentConfirmationService;

    public HandleMercadoPagoWebhookService(PaymentRepositoryPort paymentRepositoryPort,
                                           WebhookEventRepositoryPort webhookEventRepositoryPort,
                                           PaymentConfirmationService paymentConfirmationService) {
        this.paymentRepositoryPort = paymentRepositoryPort;
        this.webhookEventRepositoryPort = webhookEventRepositoryPort;
        this.paymentConfirmationService = paymentConfirmationService;
    }

    @Override
    public boolean handle(String eventId, String externalId) {
        if (eventId != null && webhookEventRepositoryPort.existsById(eventId)) {
            log.warn("Duplicate webhook event ignored. eventId={}", eventId);
            return false;
        }

        Payment payment = paymentRepositoryPort.findByExternalId(externalId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found for externalId: " + externalId));

        PaymentStatus status = paymentConfirmationService.confirm(payment);

        if (status == PaymentStatus.PROCESSING) {
            log.info("Payment still processing, skipping update. externalId={}", externalId);
            return false;
        }

        if (eventId != null) {
            webhookEventRepositoryPort.save(eventId, externalId, Instant.now());
        }

        return true;
    }
}
