package com.ironvault.payments.adapter.out.persistence;

import com.ironvault.payments.adapter.out.entity.StoreNotificationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface StoreNotificationJpaRepository extends JpaRepository<StoreNotificationEntity, UUID> {

    List<StoreNotificationEntity> findTop20ByDeliveredAtIsNullAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            Instant now);
}
