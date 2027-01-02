package com.ironvault.payments.integration;

import com.ironvault.payments.adapter.in.security.JwtTokenValidator;
import com.ironvault.payments.adapter.out.client.MerchantsClient;
import com.ironvault.payments.adapter.out.client.StoreClient;
import com.ironvault.payments.application.OutboxDispatcherService;
import com.ironvault.payments.application.PaymentReconciliationService;
import com.ironvault.payments.application.StoreNotificationService;
import com.ironvault.payments.domain.enums.OutboxEventStatus;
import com.ironvault.payments.domain.enums.PaymentStatus;
import com.ironvault.payments.domain.model.OutboxEvent;
import com.ironvault.payments.domain.model.Payment;
import com.ironvault.payments.domain.model.PaymentGatewayResult;
import com.ironvault.payments.domain.model.StoreNotification;
import com.ironvault.payments.domain.port.in.command.CreatePaymentCommand;
import com.ironvault.payments.domain.port.in.payment.CreatePaymentUseCase;
import com.ironvault.payments.domain.port.in.webhook.HandleMercadoPagoWebhookUseCase;
import com.ironvault.payments.domain.port.out.OutboxEventRepositoryPort;
import com.ironvault.payments.domain.port.out.PaymentGatewayPort;
import com.ironvault.payments.domain.port.out.PaymentRepositoryPort;
import com.ironvault.payments.domain.port.out.StoreNotificationRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class PaymentConfirmationIntegrationTest {

    private static final String SELLER_TOKEN = "TEST-seller-token";

    @MockitoBean
    private MerchantsClient merchantsClient;

    @MockitoBean
    private PaymentGatewayPort paymentGatewayPort;

    @MockitoBean
    private StoreClient storeClient;

    @MockitoBean
    private JwtTokenValidator jwtTokenValidator;

    @Autowired
    private CreatePaymentUseCase createPaymentUseCase;

    @Autowired
    private OutboxDispatcherService outboxDispatcherService;

    @Autowired
    private HandleMercadoPagoWebhookUseCase webhook;

    @Autowired
    private PaymentReconciliationService reconciliationService;

    @Autowired
    private StoreNotificationService storeNotificationService;

    @Autowired
    private PaymentRepositoryPort paymentRepositoryPort;

    @Autowired
    private OutboxEventRepositoryPort outboxEventRepositoryPort;

    @Autowired
    private StoreNotificationRepositoryPort storeNotificationRepositoryPort;

    @BeforeEach
    void setUp() {
        when(merchantsClient.getMerchantAccessToken(any())).thenReturn(SELLER_TOKEN);
        when(paymentGatewayPort.process(any())).thenAnswer(call -> result(
                String.valueOf(System.nanoTime()), PaymentStatus.PROCESSING, "pending", BigDecimal.ZERO));
    }

    @Test
    @DisplayName("Webhook should confirm with seller token, update net amount and notify store once")
    void shouldConfirmByWebhook() {
        Payment payment = createSentPayment();
        approveInGateway(payment);

        assertThat(webhook.handle("evt-" + UUID.randomUUID(), payment.getExternalId())).isTrue();

        Payment confirmed = reload(payment);
        assertThat(confirmed.getStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(confirmed.getNetAmount()).isEqualByComparingTo("147.75");

        String id = payment.getId().toString();
        when(storeClient.notifyOrderPaid(id)).thenReturn(true);
        storeNotificationService.dispatch();
        storeNotificationService.dispatch();
        verify(storeClient, times(1)).notifyOrderPaid(id);
    }

    @Test
    @DisplayName("Reconciliation should confirm payment when webhook never arrives")
    void shouldConfirmByReconciliation() {
        Payment payment = createSentPayment();
        approveInGateway(payment);

        reconciliationService.reconcile();

        assertThat(reload(payment).getStatus()).isEqualTo(PaymentStatus.APPROVED);
    }

    @Test
    @DisplayName("Store notification should be retried when store is down")
    void shouldRetryStoreNotification() throws InterruptedException {
        Payment payment = createSentPayment();
        approveInGateway(payment);
        webhook.handle(null, payment.getExternalId());

        when(storeClient.notifyOrderPaid(any())).thenReturn(false);
        Thread.sleep(20); // o aviso só vence no instante seguinte ao que foi gravado
        storeNotificationService.dispatch();

        StoreNotification pending = new StoreNotification(payment.getId(), 1);
        assertThat(storeNotificationRepositoryPort.findDue(Instant.now())).doesNotContain(pending);
        assertThat(storeNotificationRepositoryPort.findDue(Instant.now().plus(Duration.ofHours(1))))
                .contains(pending);
    }

    @Test
    @DisplayName("Should not send the same payment to the gateway twice")
    void shouldNotSendPaymentTwice() {
        Payment payment = createSentPayment();

        outboxEventRepositoryPort.save(
                new OutboxEvent(payment.getId(), OutboxEventStatus.PENDING, Instant.now()));
        outboxDispatcherService.dispatch();

        verify(paymentGatewayPort, times(1)).process(any());
        assertThat(reload(payment).getExternalId()).isEqualTo(payment.getExternalId());
    }

    private Payment createSentPayment() {
        Payment created = createPaymentUseCase.create(
                new CreatePaymentCommand(UUID.randomUUID(), new BigDecimal("150.00"), "BRL", "PIX",
                        "confirmation-test", "teste@gmail.com"),
                "ironvault-" + UUID.randomUUID());
        outboxDispatcherService.dispatch();

        Payment sent = reload(created);
        assertThat(sent.getStatus()).isEqualTo(PaymentStatus.PROCESSING);
        assertThat(sent.getExternalId()).isNotNull();
        return sent;
    }

    private void approveInGateway(Payment payment) {
        when(paymentGatewayPort.getPaymentStatus(payment.getExternalId(), SELLER_TOKEN)).thenReturn(
                result(payment.getExternalId(), PaymentStatus.APPROVED, "approved", new BigDecimal("147.75")));
    }

    private Payment reload(Payment payment) {
        return paymentRepositoryPort.findById(payment.getId()).orElseThrow();
    }

    private PaymentGatewayResult result(String externalId, PaymentStatus status, String code, BigDecimal net) {
        return new PaymentGatewayResult(externalId, status, code, code, null, null, "qr", "copia-e-cola", net);
    }
}
