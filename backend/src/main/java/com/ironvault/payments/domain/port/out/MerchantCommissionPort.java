package com.ironvault.payments.domain.port.out;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface MerchantCommissionPort {
    Optional<BigDecimal> findPercentage(UUID merchantId);
}
