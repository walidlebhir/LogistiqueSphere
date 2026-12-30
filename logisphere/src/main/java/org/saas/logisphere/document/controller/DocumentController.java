package org.saas.logisphere.document.controller;

import org.saas.logisphere.document.dto.PickupProofKind;
import org.saas.logisphere.document.dto.PickupProofView;
import org.saas.logisphere.document.service.DocumentService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
class DocumentController {
    private final DocumentService documents;
    DocumentController(DocumentService documents) { this.documents = documents; }

    @PostMapping(value = "/my-missions/{missionId}/pickup-proofs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    PickupProofView upload(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId, @PathVariable UUID missionId,
            @RequestParam PickupProofKind kind, @RequestParam("file") MultipartFile file) throws IOException {
        if (file.getSize() > 5L * 1024 * 1024) throw new org.saas.logisphere.shared.domain.DomainException("INVALID_PICKUP_PROOF", "Image trop volumineuse");
        return documents.uploadPickupProof(CurrentUser.id(jwt), tenantId, missionId, kind, file.getBytes());
    }

    @GetMapping("/my-missions/{missionId}/pickup-proofs/{proofId}")
    ResponseEntity<byte[]> driverDownload(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID missionId, @PathVariable UUID proofId) {
        return response(documents.driverPickupProof(CurrentUser.id(jwt), tenantId, missionId, proofId));
    }

    @GetMapping("/missions/{missionId}/pickup-proofs/{proofId}")
    ResponseEntity<byte[]> dispatcherDownload(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID missionId, @PathVariable UUID proofId) {
        return response(documents.dispatcherPickupProof(CurrentUser.id(jwt), tenantId, missionId, proofId));
    }

    @PostMapping(value = "/my-missions/{missionId}/delivery-signatures", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    PickupProofView uploadDeliverySignature(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID missionId, @RequestParam("file") MultipartFile file) throws IOException {
        if (file.getSize() > 5L * 1024 * 1024) throw new org.saas.logisphere.shared.domain.DomainException("INVALID_DELIVERY_SIGNATURE", "Image trop volumineuse");
        return documents.uploadDeliverySignature(CurrentUser.id(jwt), tenantId, missionId, file.getBytes());
    }

    @GetMapping("/my-missions/{missionId}/delivery-signatures/{proofId}")
    ResponseEntity<byte[]> driverDeliverySignature(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID missionId, @PathVariable UUID proofId) {
        return response(documents.driverDeliverySignature(CurrentUser.id(jwt), tenantId, missionId, proofId));
    }

    @GetMapping("/missions/{missionId}/delivery-signatures/{proofId}")
    ResponseEntity<byte[]> dispatcherDeliverySignature(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID missionId, @PathVariable UUID proofId) {
        return response(documents.dispatcherDeliverySignature(CurrentUser.id(jwt), tenantId, missionId, proofId));
    }

    @PostMapping(value = "/my-missions/{missionId}/delivery-failure-photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    PickupProofView uploadDeliveryFailurePhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID missionId, @RequestParam("file") MultipartFile file) throws IOException {
        if (file.getSize() > 5L * 1024 * 1024) throw new org.saas.logisphere.shared.domain.DomainException("INVALID_DELIVERY_FAILURE_PHOTO", "Image trop volumineuse");
        return documents.uploadDeliveryFailurePhoto(CurrentUser.id(jwt), tenantId, missionId, file.getBytes());
    }

    @GetMapping("/my-missions/{missionId}/delivery-failure-photos/{proofId}")
    ResponseEntity<byte[]> driverDeliveryFailurePhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID missionId, @PathVariable UUID proofId) {
        return response(documents.driverDeliveryFailurePhoto(CurrentUser.id(jwt), tenantId, missionId, proofId));
    }

    @GetMapping("/missions/{missionId}/delivery-failure-photos/{proofId}")
    ResponseEntity<byte[]> dispatcherDeliveryFailurePhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenantId,
            @PathVariable UUID missionId, @PathVariable UUID proofId) {
        return response(documents.dispatcherDeliveryFailurePhoto(CurrentUser.id(jwt), tenantId, missionId, proofId));
    }

    private static ResponseEntity<byte[]> response(DocumentService.ProofDownload download) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(download.contentType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=pickup-proof")
                .body(download.bytes());
    }
}
