package com.ironvault.payments.application;

import com.ironvault.payments.adapter.out.client.MerchantsClient;
import com.ironvault.payments.domain.enums.PaymentStatus;
import com.ironvault.payments.domain.enums.TransactionStatus;
import com.ironvault.payments.domain.model.Payment;
import com.ironvault.payments.domain.model.PaymentGatewayResult;
import com.ironvault.payments.domain.port.out.PaymentGatewayPort;
import com.ironvault.payments.domain.port.out.PaymentRepositoryPort;
import com.ironvault.payments.domain.port.out.StoreNotificationRepositoryPort;
import com.ironvault.payments.domain.port.out.TransactionRepositoryPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

/*
 * Pergunta ao Mercado Pago como está o pagamento e grava o resultado.
 * Usado pelo webhook e pela conferência periódica.
 */
@Service
@Slf4j
public class PaymentConfirmationService {

    private final PaymentGatewayPort paymentGatewayPort;
    private final MerchantsClient merchantsClient;
    private final PaymentRepositoryPort paymentRepositoryPort;
    private final TransactionRepositoryPort transactionRepositoryPort;
    private final StoreNotificationRepositoryPort storeNotificationRepositoryPort;
    private final TransactionTemplate transactionTemplate;

    public PaymentConfirmationService(PaymentGatewayPort paymentGatewayPort,
                                      MerchantsClient merchantsClient,
                                      PaymentRepositoryPort paymentRepositoryPort,
                                      TransactionRepositoryPort transactionRepositoryPort,
                                      StoreNotificationRepositoryPort storeNotificationRepositoryPort,
                                      PlatformTransactionManager transactionManager) {
        this.paymentGatewayPort = paymentGatewayPort;
        this.merchantsClient = merchantsClient;
        this.paymentRepositoryPort = paymentRepositoryPort;
        this.transactionRepositoryPort = transactionRepositoryPort;
        this.storeNotificationRepositoryPort = storeNotificationRepositoryPort;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public PaymentStatus confirm(Payment payment) {
        // O pagamento pertence à conta do lojista, então a consulta usa o token dele
        String sellerAccessToken = merchantsClient.getMerchantAccessToken(payment.getMerchantId());
        PaymentGatewayResult result =
                paymentGatewayPort.getPaymentStatus(payment.getExternalId(), sellerAccessToken);

        if (result.getStatus() != PaymentStatus.PROCESSING) {
            // Tudo ou nada: se o pagamento foi aprovado, o aviso para a loja também fica gravado
            transactionTemplate.executeWithoutResult(tx -> apply(payment.getId(), result));
        }

        return result.getStatus();
    }

    private void apply(UUID paymentId, PaymentGatewayResult result) {
        Payment payment = paymentRepositoryPort.findById(paymentId).orElseThrow();

        if (payment.getStatus() == PaymentStatus.APPROVED || payment.getStatus() == result.getStatus()) {
            return;
        }

        Instant now = Instant.now();
        payment.setStatus(result.getStatus());
        payment.setGatewayCode(result.getGatewayCode());
        payment.setGatewayMessage(result.getGatewayMessage());
        if (result.getNetAmount() != null) {
            payment.setNetAmount(result.getNetAmount());
        }
        payment.setUpdatedAt(now);
        paymentRepositoryPort.save(payment);

        transactionRepositoryPort.findByPaymentId(paymentId).stream().findFirst().ifPresent(tx -> {
            tx.setStatus(toTransactionStatus(result.getStatus()));
            tx.setGatewayCode(result.getGatewayCode());
            tx.setGatewayMessage(result.getGatewayMessage());
            tx.setUpdatedAt(now);
            transactionRepositoryPort.save(tx);
        });

        if (result.getStatus() == PaymentStatus.APPROVED) {
            storeNotificationRepositoryPort.schedule(paymentId);
        }

        log.info("Payment confirmed paymentId={} status={}", paymentId, result.getStatus());
    }

    private TransactionStatus toTransactionStatus(PaymentStatus status) {
        return switch (status) {
            case APPROVED -> TransactionStatus.CAPTURED;
            case REJECTED -> TransactionStatus.CANCELLED;
            case FAILED -> TransactionStatus.FAILED;
            default -> TransactionStatus.PENDING;
        };
    }
}
