package com.ironvault.payments.domain.port.out;

import com.ironvault.payments.domain.model.StoreNotification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface StoreNotificationRepositoryPort {

    void schedule(UUID paymentId);

    List<StoreNotification> findDue(Instant now);

    void markDelivered(UUID paymentId);

    void reschedule(UUID paymentId, int attempts, Instant nextAttemptAt);
}
