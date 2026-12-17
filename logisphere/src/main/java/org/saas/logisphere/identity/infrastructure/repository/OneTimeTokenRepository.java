package org.saas.logisphere.identity.infrastructure.repository;

import org.saas.logisphere.identity.infrastructure.entity.OneTimeToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OneTimeTokenRepository extends JpaRepository<OneTimeToken, UUID> {

    Optional<OneTimeToken> findByTokenHash(String tokenHash);
}
