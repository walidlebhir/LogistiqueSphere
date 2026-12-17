package org.saas.logisphere.payment.infrastructure.repository;

import org.saas.logisphere.payment.infrastructure.entity.PaymentWebhookReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PaymentWebhookReceiptRepository extends JpaRepository<PaymentWebhookReceipt, UUID> {

    boolean existsByProviderAndEventId(String provider, String eventId);
}
