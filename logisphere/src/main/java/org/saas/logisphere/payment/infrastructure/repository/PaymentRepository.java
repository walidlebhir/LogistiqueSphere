package org.saas.logisphere.payment.infrastructure.repository;

import org.saas.logisphere.payment.infrastructure.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    /** Rattachement des webhooks du PSP. */
    Optional<Payment> findByProviderAndPspReference(String provider, String pspReference);

    List<Payment> findAllByBookingIdOrderByAttemptNumberAsc(UUID bookingId);
}
