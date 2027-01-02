package com.ironvault.payments.application;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CommissionServiceTest {

    private static final BigDecimal PADRAO = new BigDecimal("1.5");

    @Test
    void lojaSemAcordoPagaAPadrao() {
        assertThat(comissaoDe200(null)).isEqualByComparingTo("3.00");
    }

    @Test
    void lojaComAcordoPagaODela() {
        assertThat(comissaoDe200("0.80")).isEqualByComparingTo("1.60");
    }

    @Test
    void lojaIsentaNaoPagaNada() {
        assertThat(comissaoDe200("0")).isZero();
    }

    private BigDecimal comissaoDe200(String percentualDaLoja) {
        var service = new CommissionService(
                id -> Optional.ofNullable(percentualDaLoja).map(BigDecimal::new), PADRAO);
        return service.feeFor(UUID.randomUUID(), new BigDecimal("200.00"));
    }
}