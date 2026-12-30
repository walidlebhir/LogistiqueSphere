package org.saas.logisphere.tracking.service;

import org.saas.logisphere.dispatch.service.DispatchService;
import org.saas.logisphere.shipment.service.ShipmentService;
import org.saas.logisphere.tracking.dto.PickupCondition;
import org.saas.logisphere.tracking.dto.PickupScanRequest;
import org.saas.logisphere.tracking.dto.PickupScanView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TrackingService {
    private final DispatchService dispatch;
    private final ShipmentService shipments;
    private final org.saas.logisphere.document.service.DocumentService documents;
    private final org.saas.logisphere.tracking.infrastructure.repository.TrackingEventRepository history;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final java.time.Clock clock;
    private final tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();

    TrackingService(DispatchService dispatch, ShipmentService shipments,
            org.saas.logisphere.document.service.DocumentService documents,
            org.saas.logisphere.tracking.infrastructure.repository.TrackingEventRepository history,
            org.springframework.context.ApplicationEventPublisher events, java.time.Clock clock) {
        this.dispatch = dispatch;
        this.shipments = shipments;
        this.documents = documents;
        this.history = history;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public PickupScanView verifyPickup(UUID userId, UUID tenantId, UUID missionId, PickupScanRequest request) {
        var mission = dispatch.lockPickupExecution(userId, tenantId, missionId, false);
        var pickup = shipments.verifyPickupScan(tenantId, mission.agencyId(), mission.legId(), mission.parcelId(), request.barcode().trim());
        return new PickupScanView(true, pickup.parcelId(), request.condition(), request.condition() == PickupCondition.DAMAGED);
    }

    /**
     * Failure command on the existing driver endpoint. The mission lock serializes failure/confirmation.
     * A deterministic per-mission key keeps old clients (without a header) idempotent.
     */
    @Transactional
    public org.saas.logisphere.dispatch.dto.MissionView failMission(UUID userId, UUID tenantId, UUID missionId,
            String clientKey, org.saas.logisphere.dispatch.dto.FailMissionRequest.FailureReason reason) {
        var ctx = dispatch.lockPickupFailureExecution(userId, tenantId, missionId);
        if (ctx == null) {
            if (reason == org.saas.logisphere.dispatch.dto.FailMissionRequest.FailureReason.MISSING_PARCEL) {
                throw new org.saas.logisphere.shared.domain.DomainException("PICKUP_FAILURE_REASON_INVALID", "Motif reserve a la collecte");
            }
            return dispatch.fail(userId, tenantId, missionId, reason.name());
        }
        if (clientKey != null && (clientKey.isBlank() || clientKey.length() > 100)) {
            throw new org.saas.logisphere.shared.domain.DomainException("IDEMPOTENCY_KEY_REQUIRED", "Cle d idempotence invalide");
        }
        String key = "pickup-failure:" + hash(tenantId + "|" + ctx.actorEmployeeId() + "|"
                + (clientKey == null ? "legacy:" + missionId : "client:" + clientKey));
        String fingerprint = hash(missionId + "|" + ctx.assignmentId() + "|" + reason.name());
        var previous = history.findByIdempotencyKey(key);
        if (previous.isPresent()) {
            var event = previous.get();
            if (!missionId.equals(event.getMissionId()) || !ctx.actorEmployeeId().equals(event.getActorEmployeeId())
                    || !fingerprint.equals(json.readTree(event.getPayload()).path("requestHash").asString())) {
                throw new org.saas.logisphere.shared.domain.DomainException("IDEMPOTENCY_KEY_REUSED", "Contenu different pour la meme cle");
            }
            return dispatch.finishFailedLinkedPickup(userId, tenantId, missionId, ctx.assignmentId(), reason.name());
        }
        if (ctx.status() != org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS) {
            throw new org.saas.logisphere.shared.domain.ConflictException("PICKUP_NOT_IN_PROGRESS", "Collecte deja terminee");
        }
        var pickup = shipments.identifyUncollectedPickup(tenantId, ctx.agencyId(), ctx.legId(), ctx.parcelId());
        var now = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var payload = json.createObjectNode().put("requestHash", fingerprint).put("pickupFailure", true)
                .put("assignmentId", ctx.assignmentId().toString()).put("reason", reason.name());
        var event = org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent.record(
                new org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent.Record(
                        pickup.shipmentId(), pickup.parcelId(), pickup.transportLegId(), missionId,
                        org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType.FAILED,
                        now, null, ctx.actorEmployeeId(), org.saas.logisphere.tracking.infrastructure.entity.EventSource.DRIVER_APP,
                        key, payload.toString()), now);
        history.saveAndFlush(event);
        var result = dispatch.finishFailedLinkedPickup(userId, tenantId, missionId, ctx.assignmentId(), reason.name());
        events.publishEvent(new org.saas.logisphere.tracking.dto.TrackingEventRecorded(event.getId(),
                pickup.shipmentId(), "FAILED", now));
        return result;
    }

    /** Single atomic command: mission lock, idempotency lookup, parcel and proof guards, custody and event. */
    @Transactional
    public org.saas.logisphere.tracking.dto.PickupConfirmationView confirmPickup(UUID userId, UUID tenantId,
            UUID missionId, String clientKey, org.saas.logisphere.tracking.dto.ConfirmPickupRequest request) {
        if (clientKey == null || clientKey.isBlank() || clientKey.length() > 100) {
            throw new org.saas.logisphere.shared.domain.DomainException("IDEMPOTENCY_KEY_REQUIRED", "Cle d idempotence requise");
        }
        var ctx = dispatch.lockPickupExecution(userId, tenantId, missionId, true);
        String key = "pickup:" + hash(tenantId + "|" + ctx.actorEmployeeId() + "|" + clientKey);
        String fingerprint = hash(missionId + "|" + ctx.assignmentId() + "|" + json.writeValueAsString(request));
        var previous = history.findByIdempotencyKey(key);
        if (previous.isPresent()) {
            var event = previous.get();
            if (!missionId.equals(event.getMissionId()) || !ctx.actorEmployeeId().equals(event.getActorEmployeeId())
                    || !fingerprint.equals(json.readTree(event.getPayload()).path("requestHash").asString())) {
                throw new org.saas.logisphere.shared.domain.DomainException("IDEMPOTENCY_KEY_REUSED", "Contenu different pour la meme cle");
            }
            return confirmation(event);
        }
        if (ctx.status() != org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS) {
            throw new org.saas.logisphere.shared.domain.ConflictException("PICKUP_NOT_IN_PROGRESS", "Collecte deja terminee");
        }
        var received = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var occurred = request.occurredAt().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        if (occurred.isAfter(received.plusSeconds(300))) {
            throw new org.saas.logisphere.shared.domain.DomainException("PICKUP_TIME_INVALID", "Heure de scan invalide");
        }
        String barcode = request.barcode().trim();
        shipments.verifyPickupScan(tenantId, ctx.agencyId(), ctx.legId(), ctx.parcelId(), barcode);
        documents.requirePickupProof(ctx, request.recoveryProofId(), false);
        if (request.condition() == PickupCondition.DAMAGED || request.damagePhotoId() != null) {
            documents.requirePickupProof(ctx, request.damagePhotoId(), true);
        }
        var verified = shipments.confirmPickup(tenantId, ctx.agencyId(), ctx.legId(), ctx.parcelId(), barcode, occurred);
        var payload = json.createObjectNode().put("requestHash", fingerprint)
                .put("pickupCommandVersion", 1).put("assignmentId", ctx.assignmentId().toString())
                .put("condition", request.condition().name()).put("recoveryProofId", request.recoveryProofId().toString());
        if (request.damagePhotoId() != null) payload.put("damagePhotoId", request.damagePhotoId().toString());
        var event = org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent.record(
                new org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent.Record(
                        verified.shipmentId(), verified.parcelId(), verified.transportLegId(), missionId,
                        org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType.SCAN_PICKUP,
                        occurred, null, ctx.actorEmployeeId(),
                        org.saas.logisphere.tracking.infrastructure.entity.EventSource.DRIVER_APP, key, payload.toString()), received);
        history.saveAndFlush(event);
        dispatch.completeCollectedPickup(userId, tenantId, missionId, ctx.assignmentId(), occurred);
        events.publishEvent(new org.saas.logisphere.tracking.dto.TrackingEventRecorded(event.getId(),
                verified.shipmentId(), "SCAN_PICKUP", occurred));
        events.publishEvent(org.saas.logisphere.shared.domain.AuditRecord.of(tenantId, userId, "SCAN_PICKUP", "SHIPMENT", verified.shipmentId()));
        return confirmation(event);
    }

    /** Single load fact. The mission lock serializes retries and concurrent loading. */
    @Transactional
    public org.saas.logisphere.tracking.dto.DeliveryLoadView scanLoad(UUID userId, UUID tenantId, UUID missionId,
            String clientKey, org.saas.logisphere.tracking.dto.DeliveryLoadRequest request) {
        if (clientKey == null || clientKey.isBlank() || clientKey.length() > 100) {
            throw new org.saas.logisphere.shared.domain.DomainException("IDEMPOTENCY_KEY_REQUIRED", "Cle d idempotence requise");
        }
        var ctx = dispatch.lockDeliveryExecution(userId, tenantId, missionId, true);
        String key = "delivery-load:" + hash(tenantId + "|" + ctx.actorEmployeeId() + "|" + clientKey);
        String fingerprint = hash(missionId + "|" + ctx.assignmentId() + "|" + json.writeValueAsString(request));
        var previous = history.findByIdempotencyKey(key);
        if (previous.isPresent()) {
            var event = previous.get();
            if (!missionId.equals(event.getMissionId()) || !ctx.actorEmployeeId().equals(event.getActorEmployeeId())
                    || !fingerprint.equals(json.readTree(event.getPayload()).path("requestHash").asString())) {
                throw new org.saas.logisphere.shared.domain.DomainException("IDEMPOTENCY_KEY_REUSED", "Contenu different pour la meme cle");
            }
            return loaded(event);
        }
        if (ctx.status() != org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS || ctx.loaded()) throw new org.saas.logisphere.shared.domain.ConflictException("DELIVERY_LOAD_ALREADY_RECORDED", "Chargement deja enregistre");
        var received = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var occurred = request.occurredAt().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        if (occurred.isAfter(received.plusSeconds(300))) {
            throw new org.saas.logisphere.shared.domain.DomainException("PICKUP_TIME_INVALID", "Heure de scan invalide");
        }
        var verified = shipments.loadDirectDelivery(tenantId, ctx.agencyId(), ctx.legId(), ctx.parcelId(), request.barcode().trim(), occurred, ctx.retryOfMissionId() != null);
        var payload = json.createObjectNode().put("requestHash", fingerprint).put("deliveryLoadVersion", 1).put("retry", ctx.retryOfMissionId() != null)
                .put("assignmentId", ctx.assignmentId().toString());
        var event = org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent.record(
                new org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent.Record(
                        verified.shipmentId(), verified.parcelId(), verified.transportLegId(), missionId,
                        org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType.SCAN_LOAD,
                        occurred, null, ctx.actorEmployeeId(),
                        org.saas.logisphere.tracking.infrastructure.entity.EventSource.DRIVER_APP, key, payload.toString()), received);
        history.saveAndFlush(event);
        dispatch.recordDeliveryLoad(userId, tenantId, missionId, ctx.assignmentId(), occurred);
        events.publishEvent(new org.saas.logisphere.tracking.dto.TrackingEventRecorded(event.getId(),
                verified.shipmentId(), "SCAN_LOAD", occurred));
        events.publishEvent(org.saas.logisphere.shared.domain.AuditRecord.of(tenantId, userId, "SCAN_LOAD", "SHIPMENT", verified.shipmentId()));
        return loaded(event);
    }

    @Transactional
    public org.saas.logisphere.tracking.dto.DeliveryLoadView departDelivery(UUID userId, UUID tenantId, UUID missionId,
            String clientKey, org.saas.logisphere.tracking.dto.DeliveryDepartureRequest request) {
        var ctx = dispatch.lockDeliveryExecution(userId, tenantId, missionId, true);
        var command = deliveryCommand(ctx, clientKey, "departure", request);
        var previous = deliveryReplay(ctx, command);
        if (previous != null) return deliveryView(previous, false);
        if (ctx.status() != org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS || !ctx.loaded() || ctx.departedAt() != null)
            throw new org.saas.logisphere.shared.domain.ConflictException("DELIVERY_DEPARTURE_INVALID", "Chargement obligatoire ou depart deja confirme");
        var received = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var occurred = deliveryTime(request.occurredAt(), ctx.loadedAt(), received);
        var fact = shipments.departDirectDelivery(tenantId, ctx.agencyId(), ctx.legId(), ctx.parcelId(), occurred, ctx.retryOfMissionId() != null);
        dispatch.recordDeliveryDeparture(userId, tenantId, missionId, ctx.assignmentId(), occurred);
        return deliveryView(recordDeliveryFact(ctx, command, fact, userId,
                org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType.OUT_FOR_DELIVERY, occurred, received), false);
    }

    @Transactional
    public org.saas.logisphere.tracking.dto.DeliveryLoadView confirmDelivery(UUID userId, UUID tenantId, UUID missionId,
            String clientKey, org.saas.logisphere.tracking.dto.ConfirmDeliveryRequest request) {
        var ctx = dispatch.lockDeliveryExecution(userId, tenantId, missionId, true);
        var command = deliveryCommand(ctx, clientKey, "confirmation", request);
        var previous = deliveryReplay(ctx, command);
        if (previous != null) return deliveryView(previous, true);
        if (ctx.status() != org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS || ctx.departedAt() == null)
            throw new org.saas.logisphere.shared.domain.ConflictException("DELIVERY_NOT_DEPARTED", "Depart obligatoire ou livraison deja terminee");
        var received = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var occurred = deliveryTime(request.occurredAt(), ctx.departedAt(), received);
        documents.requireDeliverySignature(ctx, request.signatureId());
        var fact = shipments.completeDirectDelivery(tenantId, ctx.agencyId(), ctx.legId(), ctx.parcelId(), missionId,
                request.barcode().trim(), request.recipientName(), request.signatureId(), occurred,
                request.latitude(), request.longitude(), request.locationJustification());
        dispatch.completeDelivered(userId, tenantId, missionId, ctx.assignmentId());
        return deliveryView(recordDeliveryFact(ctx, command, fact, userId,
                org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType.DELIVERED, occurred, received), true);
    }

    @Transactional
    public org.saas.logisphere.tracking.dto.DeliveryLoadView failDelivery(UUID userId, UUID tenantId, UUID missionId,
            String clientKey, org.saas.logisphere.tracking.dto.FailDeliveryRequest request) {
        var ctx = dispatch.lockDeliveryExecution(userId, tenantId, missionId, true);
        var command = deliveryCommand(ctx, clientKey, "failure", request);
        var previous = deliveryReplay(ctx, command);
        if (previous != null) return failedDeliveryView(previous);
        if (ctx.status() != org.saas.logisphere.dispatch.dto.MissionStatus.IN_PROGRESS || ctx.departedAt() == null)
            throw new org.saas.logisphere.shared.domain.ConflictException("DELIVERY_NOT_DEPARTED", "Depart obligatoire ou mission terminee");
        var reason = request.reason().name();
        if (("ABSENT".equals(reason) || "DAMAGED".equals(reason)) && request.photoId() == null)
            throw new org.saas.logisphere.shared.domain.DomainException("DELIVERY_FAILURE_PHOTO_REQUIRED", "Photo obligatoire");
        if ("OTHER".equals(reason) && (request.comment() == null || request.comment().isBlank()))
            throw new org.saas.logisphere.shared.domain.DomainException("DELIVERY_FAILURE_COMMENT_REQUIRED", "Commentaire obligatoire");
        if (request.photoId() != null) documents.requireDeliveryFailurePhoto(ctx, request.photoId());
        var received = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var occurred = deliveryTime(request.occurredAt(), ctx.departedAt(), received);
        var fact = shipments.failDirectDelivery(tenantId, ctx.agencyId(), ctx.legId(), ctx.parcelId(), occurred);
        dispatch.finishFailedDelivery(userId, tenantId, missionId, ctx.assignmentId(), reason,
                request.comment() == null ? null : request.comment().trim(), request.photoId(), occurred);
        return failedDeliveryView(recordDeliveryFact(ctx, command, fact, userId,
                org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType.FAILED, occurred, received));
    }

    private static org.saas.logisphere.tracking.dto.DeliveryLoadView failedDeliveryView(
            org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent event) {
        return new org.saas.logisphere.tracking.dto.DeliveryLoadView(event.getId(), event.getMissionId(), event.getShipmentId(),
                event.getParcelId(), "FAILED", "DELIVERY_FAILED", event.getOccurredAt(), event.getReceivedAt());
    }

    private record DeliveryCommand(String key, String fingerprint) {}
    private DeliveryCommand deliveryCommand(org.saas.logisphere.dispatch.dto.DeliveryExecution ctx, String clientKey,
            String action, Object request) {
        if (clientKey == null || clientKey.isBlank() || clientKey.length() > 100)
            throw new org.saas.logisphere.shared.domain.DomainException("IDEMPOTENCY_KEY_REQUIRED", "Cle d idempotence requise");
        return new DeliveryCommand("delivery-" + action + ":" + hash(ctx.tenantId() + "|" + ctx.actorEmployeeId() + "|" + clientKey),
                hash(ctx.missionId() + "|" + ctx.assignmentId() + "|" + json.writeValueAsString(request)));
    }

    private org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent deliveryReplay(
            org.saas.logisphere.dispatch.dto.DeliveryExecution ctx, DeliveryCommand command) {
        var event = history.findByIdempotencyKey(command.key()).orElse(null);
        if (event != null && (!ctx.missionId().equals(event.getMissionId()) || !ctx.actorEmployeeId().equals(event.getActorEmployeeId())
                || !command.fingerprint().equals(json.readTree(event.getPayload()).path("requestHash").asString())))
            throw new org.saas.logisphere.shared.domain.DomainException("IDEMPOTENCY_KEY_REUSED", "Contenu different pour la meme cle");
        return event;
    }

    private static java.time.Instant deliveryTime(java.time.Instant provided, java.time.Instant lowerBound, java.time.Instant received) {
        var occurred = provided.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        if (lowerBound == null || occurred.isBefore(lowerBound) || occurred.isAfter(received.plusSeconds(300)))
            throw new org.saas.logisphere.shared.domain.DomainException("DELIVERY_TIME_INVALID", "Horodatage de livraison invalide");
        return occurred;
    }

    private org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent recordDeliveryFact(
            org.saas.logisphere.dispatch.dto.DeliveryExecution ctx, DeliveryCommand command,
            org.saas.logisphere.shipment.dto.DeliveryFact fact, UUID userId,
            org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType type,
            java.time.Instant occurred, java.time.Instant received) {
        var payload = json.createObjectNode().put("requestHash", command.fingerprint()).put("deliveryCommandVersion", 1)
                .put("assignmentId", ctx.assignmentId().toString());
        // No GPS, recipient name, or signature in the tracking stream.
        var event = org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent.record(
                new org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent.Record(
                        fact.shipmentId(), fact.parcelId(), fact.transportLegId(), ctx.missionId(), type,
                        occurred, null, ctx.actorEmployeeId(),
                        org.saas.logisphere.tracking.infrastructure.entity.EventSource.DRIVER_APP, command.key(), payload.toString()), received);
        history.saveAndFlush(event);
        events.publishEvent(new org.saas.logisphere.tracking.dto.TrackingEventRecorded(event.getId(), fact.shipmentId(), type.name(), occurred));
        if (type != org.saas.logisphere.tracking.infrastructure.entity.TrackingEventType.FAILED)
            events.publishEvent(new org.saas.logisphere.tracking.dto.DeliveryRecipientNotification(event.getId(), ctx.tenantId(), fact.shipmentId(),
                fact.recipientAddressId(), fact.recipientPhone(), fact.trackingNumber(), type.name(), occurred));
        events.publishEvent(org.saas.logisphere.shared.domain.AuditRecord.of(ctx.tenantId(), userId, type.name(), "SHIPMENT", fact.shipmentId()));
        return event;
    }

    private static org.saas.logisphere.tracking.dto.DeliveryLoadView deliveryView(
            org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent event, boolean completed) {
        return new org.saas.logisphere.tracking.dto.DeliveryLoadView(event.getId(), event.getMissionId(), event.getShipmentId(), event.getParcelId(),
                completed ? "COMPLETED" : "IN_PROGRESS", completed ? "DELIVERED" : "OUT_FOR_DELIVERY", event.getOccurredAt(), event.getReceivedAt());
    }

    private org.saas.logisphere.tracking.dto.DeliveryLoadView loaded(
            org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent event) {
        return new org.saas.logisphere.tracking.dto.DeliveryLoadView(event.getId(), event.getMissionId(), event.getShipmentId(),
                event.getParcelId(), "IN_PROGRESS", json.readTree(event.getPayload()).path("retry").asBoolean(false) ? "DELIVERY_FAILED" : "IN_TRANSIT", event.getOccurredAt(), event.getReceivedAt());
    }

    private static org.saas.logisphere.tracking.dto.PickupConfirmationView confirmation(
            org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent event) {
        return new org.saas.logisphere.tracking.dto.PickupConfirmationView(event.getId(), event.getMissionId(),
                event.getShipmentId(), event.getParcelId(), "COMPLETED", "PICKED_UP", event.getOccurredAt(), event.getReceivedAt());
    }

    private static String hash(String value) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
