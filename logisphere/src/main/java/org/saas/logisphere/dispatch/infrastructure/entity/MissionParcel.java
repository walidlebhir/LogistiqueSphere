package org.saas.logisphere.dispatch.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Colis traité par une mission (table mission_parcel) ; {@code scannedAt} est renseigné au premier scan. */
@Embeddable
public record MissionParcel(
        @Column(name = "parcel_id", nullable = false) UUID parcelId,
        @Column(name = "scanned_at") Instant scannedAt) {

    public MissionParcel {
        Objects.requireNonNull(parcelId, "parcelId");
    }
}
