package org.saas.logisphere.tracking.dto;

import java.util.UUID;

public record PickupScanView(boolean matched, UUID parcelId, PickupCondition condition, boolean damagePhotoRequired) {}
