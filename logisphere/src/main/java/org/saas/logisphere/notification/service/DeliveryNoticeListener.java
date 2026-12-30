package org.saas.logisphere.notification.service;

import org.saas.logisphere.tracking.dto.DeliveryRecipientNotification;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class DeliveryNoticeListener {
    private final JdbcTemplate jdbc;
    DeliveryNoticeListener(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onDeliveryNotice(DeliveryRecipientNotification notice) {
        String phone = notice.recipientPhone();
        jdbc.update("""
                insert into notification.delivery_notice
                (tracking_event_id, tenant_id, shipment_id, recipient_address_id, recipient_phone, tracking_number, template_code, status, occurred_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?) on conflict (tracking_event_id) do nothing
                """, notice.trackingEventId(), notice.tenantId(), notice.shipmentId(), notice.recipientAddressId(),
                phone, notice.trackingNumber(), notice.templateCode(), phone == null || phone.isBlank() ? "MISSING_CONTACT" : "PENDING",
                java.sql.Timestamp.from(notice.occurredAt()));
    }
}
