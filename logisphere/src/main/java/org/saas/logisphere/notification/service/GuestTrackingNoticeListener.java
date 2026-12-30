package org.saas.logisphere.notification.service;
import org.saas.logisphere.shipment.dto.GuestTrackingNoticeRequested;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Timestamp;

@Component
class GuestTrackingNoticeListener {
    private final JdbcTemplate jdbc;
    GuestTrackingNoticeListener(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void request(GuestTrackingNoticeRequested notice) {
        String phone = notice.recipientPhone();
        var at = Timestamp.from(notice.occurredAt());
        jdbc.update("""
                insert into notification.guest_tracking_notice(shipment_id, tenant_id, recipient_phone, status, occurred_at, next_attempt_at)
                values (?, ?, ?, ?, ?, ?) on conflict (shipment_id) do nothing
                """, notice.shipmentId(), notice.tenantId(), phone, phone == null || phone.isBlank() ? "MISSING_CONTACT" : "PENDING", at, at);
    }
}
