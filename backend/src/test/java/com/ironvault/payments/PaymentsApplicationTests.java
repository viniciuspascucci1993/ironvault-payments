package com.ironvault.payments;

import com.ironvault.payments.adapter.in.security.JwtTokenValidator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class PaymentsApplicationTests {

    @MockitoBean
    private JwtTokenValidator jwtTokenValidator;

    @Test
    void contextLoads() {
    }
}
