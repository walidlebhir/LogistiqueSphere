package org.saas.logisphere.document.dto;

import java.util.UUID;

public record PickupProofView(UUID id, PickupProofKind kind, String contentType, long sizeBytes) {}
