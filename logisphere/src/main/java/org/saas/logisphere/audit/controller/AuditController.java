package org.saas.logisphere.audit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.saas.logisphere.audit.dto.AuditEventView;
import org.saas.logisphere.audit.service.AuditService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Consultation du journal d'audit d'un transporteur, sous {@code /api/v1/tenants/{tenantId}/audit-events}. */
@Tag(name = "Audit", description = "Journal des actions sensibles du transporteur (ADMIN)")
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/audit-events")
class AuditController {

    private final AuditService audit;

    AuditController(AuditService audit) {
        this.audit = audit;
    }

    @Operation(summary = "Journal d'audit", description = "Du plus récent au plus ancien. Rôle : ADMIN. US-ADM-11.")
    @GetMapping
    PageResponse<AuditEventView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
                                      @RequestParam(required = false) String action,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return audit.list(CurrentUser.id(jwt), tenantId, action, page, size);
    }
}
