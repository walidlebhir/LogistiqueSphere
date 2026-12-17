package org.saas.logisphere.identity.dto;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public record UserView(UUID id, String email, String firstName, String lastName, String phone, String locale,
                String status) {
}
