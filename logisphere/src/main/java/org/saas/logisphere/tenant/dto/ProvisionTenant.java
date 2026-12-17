package org.saas.logisphere.tenant.dto;

import java.util.List;
import java.util.UUID;

public record ProvisionTenant(String provisioningKey, String odooRef, String name, String adminEmail, String adminLocale) {
}
