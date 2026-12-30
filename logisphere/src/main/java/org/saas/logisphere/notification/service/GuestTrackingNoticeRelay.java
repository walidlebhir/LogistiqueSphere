package org.saas.logisphere.notification.service;

import org.saas.logisphere.shipment.service.ShipmentService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Optional transactional SMS relay. The provider MUST honor the stable Idempotency-Key even after
 * a timeout/crash. Never log the webhook request, response, contact, exception or guest credential.
 */
@Component
@ConditionalOnProperty(name = "logisphere.notification.guest-sms-enabled", havingValue = "true")
class GuestTrackingNoticeRelay {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final ShipmentService shipments;
    private final Clock clock;
    private final RestClient http;
    private final URI endpoint;
    private final String apiKey;

    GuestTrackingNoticeRelay(JdbcTemplate jdbc, TransactionTemplate transactions, ShipmentService shipments, Clock clock,
            @Value("${logisphere.notification.guest-sms-webhook-url:}") String endpoint,
            @Value("${logisphere.notification.guest-sms-webhook-key:}") String apiKey) {
        this.jdbc = jdbc; this.transactions = transactions; this.shipments = shipments; this.clock = clock;
        this.endpoint = URI.create(endpoint);
        if (!"https".equals(this.endpoint.getScheme()) || this.endpoint.getHost() == null
                || this.endpoint.getRawUserInfo() != null || this.endpoint.getRawFragment() != null || this.endpoint.getRawQuery() != null
                || apiKey.isBlank()) throw new IllegalArgumentException("Guest SMS relay requires HTTPS and a configured API key");
        this.apiKey = apiKey;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @Scheduled(initialDelayString = "${logisphere.notification.guest-sms-initial-delay:PT10S}",
            fixedDelayString = "${logisphere.notification.guest-sms-interval:PT5S}")
    void relay() {
        for (int i = 0; i < 20; i++) {
            if (!Boolean.TRUE.equals(transactions.execute(tx -> sendOne()))) break;
        }
    }

    private boolean sendOne() {
        var found = jdbc.query("""
                select shipment_id, tenant_id, recipient_phone, attempts from notification.guest_tracking_notice
                where status = 'PENDING' and next_attempt_at <= ? order by next_attempt_at, shipment_id
                limit 1 for update skip locked
                """, (rs, row) -> new Notice(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3), rs.getInt(4)),
                Timestamp.from(clock.instant()));
        if (found.isEmpty()) return false;
        var notice = found.getFirst();
        var url = shipments.guestTrackingNoticeLink(notice.tenantId(), notice.shipmentId());
        if (url.isEmpty()) {
            jdbc.update("update notification.guest_tracking_notice set status='CANCELLED' where shipment_id=?", notice.shipmentId());
            return true;
        }
        try {
            var response = http.post().uri(endpoint).headers(h -> h.setBearerAuth(apiKey))
                    .header("Idempotency-Key", "guest-tracking-" + notice.shipmentId())
                    .body(Map.of("recipient", notice.phone(), "templateCode", "GUEST_TRACKING_LINK", "link", url.get()))
                    .retrieve().toBodilessEntity();
            if (!response.getStatusCode().is2xxSuccessful()) throw new IllegalStateException("SMS relay refused");
        } catch (RuntimeException failure) {
            long delay = Math.min(3600L, 30L * (1L << Math.min(7, notice.attempts())));
            jdbc.update("update notification.guest_tracking_notice set attempts=attempts+1, next_attempt_at=? where shipment_id=?",
                    Timestamp.from(clock.instant().plusSeconds(delay)), notice.shipmentId());
            return true;
        }
        jdbc.update("update notification.guest_tracking_notice set status='SENT', sent_at=?, attempts=attempts+1 where shipment_id=?",
                Timestamp.from(clock.instant()), notice.shipmentId());
        return true;
    }

    private record Notice(UUID shipmentId, UUID tenantId, String phone, int attempts) { }
}
