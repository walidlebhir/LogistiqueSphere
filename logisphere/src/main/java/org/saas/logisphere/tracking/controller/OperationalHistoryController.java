package org.saas.logisphere.tracking.controller;

import org.saas.logisphere.dispatch.service.DispatchService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.shipment.dto.ShipmentOperationsSummary;
import org.saas.logisphere.tracking.dto.OperationalShipmentHistory;
import org.saas.logisphere.tracking.service.OperationalHistoryService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/shipments")
class OperationalHistoryController {
    private final OperationalHistoryService history;
    private final DispatchService dispatch;

    OperationalHistoryController(OperationalHistoryService history, DispatchService dispatch) {
        this.history = history;
        this.dispatch = dispatch;
    }

    @GetMapping
    ResponseEntity<PageResponse<ShipmentOperationsSummary>> list(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tenantId, @RequestParam(defaultValue = "") String tracking,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .body(dispatch.operationsShipments(CurrentUser.id(jwt), tenantId, tracking, page, size));
    }

    @GetMapping("/{shipmentId}/history")
    ResponseEntity<OperationalShipmentHistory> get(@AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tenantId, @PathVariable UUID shipmentId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .body(history.get(CurrentUser.id(jwt), tenantId, shipmentId));
    }
}
