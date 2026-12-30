package com.ironvault.payments.adapter.out.persistence;

import com.ironvault.payments.adapter.out.entity.StoreNotificationEntity;
import com.ironvault.payments.domain.model.StoreNotification;
import com.ironvault.payments.domain.port.out.StoreNotificationRepositoryPort;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public class StoreNotificationRepositoryAdapter implements StoreNotificationRepositoryPort {

    private final StoreNotificationJpaRepository jpaRepository;

    public StoreNotificationRepositoryAdapter(StoreNotificationJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void schedule(UUID paymentId) {
        if (!jpaRepository.existsById(paymentId)) {
            jpaRepository.save(new StoreNotificationEntity(paymentId, Instant.now()));
        }
    }

    @Override
    public List<StoreNotification> findDue(Instant now) {
        return jpaRepository
                .findTop20ByDeliveredAtIsNullAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(now)
                .stream()
                .map(e -> new StoreNotification(e.getPaymentId(), e.getAttempts()))
                .toList();
    }

    @Override
    public void markDelivered(UUID paymentId) {
        jpaRepository.findById(paymentId).ifPresent(e -> {
            e.setDeliveredAt(Instant.now());
            jpaRepository.save(e);
        });
    }

    @Override
    public void reschedule(UUID paymentId, int attempts, Instant nextAttemptAt) {
        jpaRepository.findById(paymentId).ifPresent(e -> {
            e.setAttempts(attempts);
            e.setNextAttemptAt(nextAttemptAt);
            jpaRepository.save(e);
        });
    }
}
