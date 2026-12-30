package com.ironvault.payments.domain.model;

import java.util.UUID;

public record StoreNotification(UUID paymentId, int attempts) { }
