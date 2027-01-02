package com.ironvault.payments.adapter.out.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "merchant_commissions")
@Getter
@Setter
@NoArgsConstructor
public class MerchantCommissionEntity {

    @Id
    private UUID merchantId;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal percentage;
}
