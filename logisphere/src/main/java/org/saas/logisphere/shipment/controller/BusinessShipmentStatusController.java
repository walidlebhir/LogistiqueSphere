package org.saas.logisphere.shipment.controller;
import org.saas.logisphere.shipment.service.ShipmentService;
import org.saas.logisphere.shipment.dto.BusinessShipmentStatus;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;
@RestController
@RequestMapping("/api/v1/customers/me/organization/bookings")
class BusinessShipmentStatusController {
    private final ShipmentService shipments;
    BusinessShipmentStatusController(ShipmentService shipments) { this.shipments = shipments; }
    @GetMapping("/{bookingId}/shipment-status")
    BusinessShipmentStatus status(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        return shipments.businessShipmentStatus(CurrentUser.id(jwt), bookingId);
    }
}
