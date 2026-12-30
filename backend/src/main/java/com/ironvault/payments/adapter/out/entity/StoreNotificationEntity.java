package com.ironvault.payments.adapter.out.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "store_notifications")
@Getter
@Setter
@NoArgsConstructor
public class StoreNotificationEntity {

    @Id
    private UUID paymentId;

    private int attempts;
    private Instant createdAt;
    private Instant nextAttemptAt;
    private Instant deliveredAt;

    public StoreNotificationEntity(UUID paymentId, Instant now) {
        this.paymentId = paymentId;
        this.createdAt = now;
        this.nextAttemptAt = now;
    }
}
