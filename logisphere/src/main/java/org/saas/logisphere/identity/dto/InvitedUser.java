package org.saas.logisphere.identity.dto;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public record InvitedUser(UUID userId, boolean newAccount) {
}
