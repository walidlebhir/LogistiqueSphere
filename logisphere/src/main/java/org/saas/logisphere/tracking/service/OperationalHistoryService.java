package org.saas.logisphere.tracking.service;

import org.saas.logisphere.dispatch.dto.MissionView;
import org.saas.logisphere.dispatch.service.DispatchService;
import org.saas.logisphere.document.dto.PickupProofKind;
import org.saas.logisphere.document.dto.PickupProofView;
import org.saas.logisphere.document.service.DocumentService;
import org.saas.logisphere.tracking.dto.OperationalShipmentHistory;
import org.saas.logisphere.tracking.infrastructure.entity.TrackingEvent;
import org.saas.logisphere.tracking.infrastructure.repository.TrackingEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OperationalHistoryService {
    private final DispatchService dispatch;
    private final DocumentService documents;
    private final TrackingEventRepository events;
    private final JsonMapper json = JsonMapper.builder().build();

    OperationalHistoryService(DispatchService dispatch, DocumentService documents, TrackingEventRepository events) {
        this.dispatch = dispatch;
        this.documents = documents;
        this.events = events;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OperationalShipmentHistory get(UUID userId, UUID tenantId, UUID shipmentId) {
        // Resolve membership, shipment ownership and agency scope before reading the event journal.
        var context = dispatch.shipmentOperations(userId, tenantId, shipmentId);
        var shipment = context.shipment();
        Map<UUID, MissionView> missionById = context.missions().stream()
                .collect(Collectors.toMap(MissionView::id, Function.identity()));
        var facts = events.findAllByShipmentIdOrderByOccurredAtAscReceivedAtAscIdAsc(shipmentId).stream()
                .filter(e -> !context.agencyScoped() || e.getMissionId() == null || missionById.containsKey(e.getMissionId()))
                .toList();
        var names = dispatch.historyActorNames(userId, tenantId, facts.stream().map(TrackingEvent::getActorEmployeeId)
                .filter(Objects::nonNull).distinct().toList());
        var result = new ArrayList<OperationalShipmentHistory.EventView>();
        for (var fact : facts) {
            var mission = fact.getMissionId() == null ? null : missionById.get(fact.getMissionId());
            List<PickupProofView> proofs = new ArrayList<>();
            String condition = null, reason = null, comment = null;
            // Only domain facts are exposed; never return payload/credentials or unlinked uploads.
            if (mission != null) {
                var payload = payload(fact);
                switch (fact.getEventType()) {
                    case SCAN_PICKUP -> {
                        condition = knownCondition(payload.path("condition").asText(null));
                        addProof(userId, tenantId, fact, readUuid(payload, "recoveryProofId"), proofs,
                                PickupProofKind.RECOVERY_PHOTO, PickupProofKind.RECOVERY_SIGNATURE);
                        addProof(userId, tenantId, fact, readUuid(payload, "damagePhotoId"), proofs, PickupProofKind.DAMAGE_PHOTO);
                    }
                    case DELIVERED -> {
                        var pod = shipment.deliveryProof();
                        if (pod != null && fact.getMissionId().equals(pod.missionId()))
                            addProof(userId, tenantId, fact, pod.signatureId(), proofs, PickupProofKind.DELIVERY_SIGNATURE);
                    }
                    case FAILED -> {
                        reason = mission.failureReason();
                        var failed = context.failures().get(fact.getMissionId());
                        if (failed != null) {
                            comment = failed.comment();
                            addProof(userId, tenantId, fact, failed.photoId(), proofs, PickupProofKind.DELIVERY_FAILURE_PHOTO);
                        }
                    }
                    default -> { }
                }
            }
            UUID actorId = fact.getActorEmployeeId();
            // Partner/system facts remain visible, but employee identifiers are disclosed only for this tenant.
            UUID visibleActor = actorId != null && names.containsKey(actorId) ? actorId : null;
            result.add(new OperationalShipmentHistory.EventView(fact.getId(), fact.getEventType().name(),
                    fact.getSource().name(), fact.getOccurredAt(), fact.getReceivedAt(), fact.getMissionId(),
                    fact.getParcelId(), fact.getTransportLegId(), visibleActor,
                    visibleActor == null ? null : names.get(visibleActor),
                    condition, reason, comment, List.copyOf(proofs)));
        }
        return new OperationalShipmentHistory(shipment.shipment(), shipment.parcels(), shipment.segments(),
                context.missions(), List.copyOf(result));
    }

    private JsonNode payload(TrackingEvent event) {
        return event.getPayload() == null ? json.createObjectNode() : json.readTree(event.getPayload());
    }

    private static UUID readUuid(JsonNode payload, String key) {
        String value = payload.path(key).asText(null);
        if (value == null) return null;
        try { return UUID.fromString(value); }
        catch (IllegalArgumentException invalid) { return null; }
    }

    private static String knownCondition(String value) {
        return "GOOD".equals(value) || "DAMAGED".equals(value) ? value : null;
    }

    private void addProof(UUID userId, UUID tenantId, TrackingEvent event, UUID documentId,
            List<PickupProofView> target, PickupProofKind... kinds) {
        documents.historyProof(userId, tenantId, event.getMissionId(), event.getParcelId(), documentId, kinds)
                .ifPresent(target::add);
    }
}
