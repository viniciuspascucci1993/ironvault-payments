package com.ironvault.payments.application;

import com.ironvault.payments.domain.port.out.MerchantCommissionPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/** Calcula a comissão do IronVault: a combinada com a loja ou, se não houver, a padrão. */
@Service
public class CommissionService {

    private final MerchantCommissionPort commissionPort;
    private final BigDecimal defaultPercentage;

    public CommissionService(MerchantCommissionPort commissionPort,
                             @Value("${app.ironvault.commission-percentage}") BigDecimal defaultPercentage) {
        this.commissionPort = commissionPort;
        this.defaultPercentage = defaultPercentage;
    }

    public BigDecimal feeFor(UUID merchantId, BigDecimal amount) {
        BigDecimal percentage = commissionPort.findPercentage(merchantId).orElse(defaultPercentage);
        return amount.multiply(percentage).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }
}
