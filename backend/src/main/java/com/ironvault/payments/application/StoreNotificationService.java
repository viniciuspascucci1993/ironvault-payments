package com.ironvault.payments.application;

import com.ironvault.payments.adapter.out.client.StoreClient;
import com.ironvault.payments.domain.model.StoreNotification;
import com.ironvault.payments.domain.port.out.StoreNotificationRepositoryPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/*
 * Avisa a loja que o pagamento foi aprovado e insiste até ela confirmar.
 * Repetir é seguro: a loja ignora pedido que já está pago.
 */
@Service
@Slf4j
public class StoreNotificationService {

    private static final long MAX_DELAY_SECONDS = 600;

    private final StoreNotificationRepositoryPort repository;
    private final StoreClient storeClient;

    public StoreNotificationService(StoreNotificationRepositoryPort repository, StoreClient storeClient) {
        this.repository = repository;
        this.storeClient = storeClient;
    }

    @Scheduled(initialDelayString = "${app.store.notify-delay-ms:3000}",
            fixedDelayString = "${app.store.notify-delay-ms:3000}")
    public void dispatch() {
        for (StoreNotification notification : repository.findDue(Instant.now())) {
            if (storeClient.notifyOrderPaid(notification.paymentId().toString())) {
                repository.markDelivered(notification.paymentId());
                continue;
            }

            int attempts = notification.attempts() + 1;
            Instant next = Instant.now().plus(delayAfter(attempts));
            repository.reschedule(notification.paymentId(), attempts, next);
            log.warn("Store not notified, will retry. paymentId={} attempts={} next={}",
                    notification.paymentId(), attempts, next);
        }
    }

    // 10s, 20s, 40s... até no máximo 10 minutos
    private Duration delayAfter(int attempts) {
        long seconds = 10L << Math.min(attempts - 1, 6);
        return Duration.ofSeconds(Math.min(seconds, MAX_DELAY_SECONDS));
    }
}
