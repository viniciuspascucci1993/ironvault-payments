package com.ironvault.payments.application;

import com.ironvault.payments.domain.model.Payment;
import com.ironvault.payments.domain.port.out.PaymentRepositoryPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/*
 * Rede de segurança do webhook: confere de tempos em tempos os Pix ainda em aberto,
 * para o pagamento ser confirmado mesmo que o aviso do Mercado Pago não chegue.
 */
@Service
@Slf4j
public class PaymentReconciliationService {

    private static final Duration WINDOW = Duration.ofDays(3);

    private final PaymentRepositoryPort paymentRepositoryPort;
    private final PaymentConfirmationService paymentConfirmationService;

    public PaymentReconciliationService(PaymentRepositoryPort paymentRepositoryPort,
                                        PaymentConfirmationService paymentConfirmationService) {
        this.paymentRepositoryPort = paymentRepositoryPort;
        this.paymentConfirmationService = paymentConfirmationService;
    }

    @Scheduled(initialDelayString = "${app.mercadopago.reconcile-delay-ms:120000}",
            fixedDelayString = "${app.mercadopago.reconcile-delay-ms:120000}")
    public void reconcile() {
        for (Payment payment : paymentRepositoryPort.findAwaitingConfirmation(Instant.now().minus(WINDOW))) {
            try {
                paymentConfirmationService.confirm(payment);
            } catch (Exception ex) {
                log.warn("Reconciliation failed, will retry. paymentId={} error={}",
                        payment.getId(), ex.getMessage());
            }
        }
    }
}
