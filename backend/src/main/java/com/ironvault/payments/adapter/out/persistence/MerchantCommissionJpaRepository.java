package com.ironvault.payments.adapter.out.persistence;

import com.ironvault.payments.adapter.out.entity.MerchantCommissionEntity;
import com.ironvault.payments.domain.port.out.MerchantCommissionPort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface MerchantCommissionJpaRepository extends
        JpaRepository<MerchantCommissionEntity, UUID> , MerchantCommissionPort {

    @Override
    default Optional<BigDecimal> findPercentage(UUID merchantId) {
        return findById(merchantId).map(MerchantCommissionEntity::getPercentage);
    }
}
