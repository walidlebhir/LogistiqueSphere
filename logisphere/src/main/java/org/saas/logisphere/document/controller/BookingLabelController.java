package org.saas.logisphere.document.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.saas.logisphere.document.service.DocumentService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import java.util.UUID;

@RestController
@Tag(name = "Document")
class BookingLabelController {
    private final DocumentService documents;

    BookingLabelController(DocumentService documents) { this.documents = documents; }

    @Operation(operationId = "downloadBookingLabel", summary = "Télécharger l'étiquette privée du colis")
    @ApiResponse(responseCode = "200", description = "PDF privé, sans cache",
            content = @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "401", description = "Authentification requise", content = @Content)
    @ApiResponse(responseCode = "403", description = "Accès client non autorisé",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Réservation ou étiquette introuvable dans cette organisation",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "LABEL_UNAVAILABLE",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(value = "/api/v1/customers/me/organization/bookings/{bookingId}/label", produces = MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> label(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        var download = documents.bookingLabel(CurrentUser.id(jwt), bookingId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(download.filename()).build().toString())
                .body(download.pdf());
    }
}
