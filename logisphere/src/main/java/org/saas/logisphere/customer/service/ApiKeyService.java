package org.saas.logisphere.customer.service;

import org.saas.logisphere.customer.dto.ApiKeyPrincipal;
import org.saas.logisphere.customer.dto.ApiKeyView;
import org.saas.logisphere.customer.dto.ApiScopes;
import org.saas.logisphere.customer.dto.CreatedApiKey;
import org.saas.logisphere.customer.infrastructure.entity.ApiKey;
import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.repository.ApiKeyRepository;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Clés d'API des organisations B2B (US-B2B-07, RG-B2B-04/05).
 * <ul>
 *   <li>Gestion réservée à l'OWNER : création (valeur affichée une seule fois), liste, révocation immédiate.</li>
 *   <li>Format : {@code lsk_<8 hex>_<43 car. Base64 URL>} (256 bits aléatoires) ; seule l'empreinte SHA-256
 *   est stockée, le préfixe {@code lsk_<8 hex>} sert à la reconnaître.</li>
 *   <li>{@link #authenticate} : appelé par le filtre de sécurité de {@code /api/v1/integration/**} ; refuse une clé
 *   inconnue, révoquée ou expirée, applique la limite de débit, compte l'appel et le journalise (identifiant de la
 *   clé seulement, jamais sa valeur).</li>
 * </ul>
 */
@Service
@Transactional
public class ApiKeyService {

    static final int DEFAULT_RATE_LIMIT = 60;
    static final String KEY_PREFIX = "lsk_";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ApiKeyRepository keys;
    private final OrganizationAccess access;
    private final ApiRateLimiter rateLimiter;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ApiKeyService(ApiKeyRepository keys, OrganizationAccess access, ApiRateLimiter rateLimiter,
                  ApplicationEventPublisher events, Clock clock) {
        this.keys = keys;
        this.access = access;
        this.rateLimiter = rateLimiter;
        this.events = events;
        this.clock = clock;
    }

    /** Résultat d'une authentification par clé : appelant autorisé, ou motif de refus (401 / 429). */
    public record Authentication(ApiKeyPrincipal principal, String failureCode, long retryAfterSeconds) {

        public boolean succeeded() {
            return principal != null;
        }
    }

    // ---------------------------------------------------------------- Gestion (OWNER)

    public CreatedApiKey create(UUID userId, String name, List<String> scopes, Instant expiresAt,
                                Integer rateLimitPerMinute) {
        Customer owner = access.requireOwner(userId);
        Set<String> granted = validateScopes(scopes);
        String publicPart = KEY_PREFIX + randomHex(4);
        String secret = publicPart + "_" + randomToken();
        ApiKey key = keys.save(ApiKey.issue(owner.getOrganizationId(), owner.getId(), name, publicPart,
                B2bRules.sha256(secret), JSON.writeValueAsString(granted),
                rateLimitPerMinute == null ? DEFAULT_RATE_LIMIT : rateLimitPerMinute, expiresAt, clock.instant()));
        events.publishEvent(new AuditRecord(null, owner.getUserId(), "B2B_API_KEY_CREATED", "API_KEY", key.getId(),
                Map.of("organizationId", owner.getOrganizationId(), "scopes", List.copyOf(granted))));
        return new CreatedApiKey(view(key), secret);
    }

    @Transactional(readOnly = true)
    public List<ApiKeyView> list(UUID userId) {
        Customer owner = access.requireOwner(userId);
        return keys.findAllByOrganizationIdOrderByCreatedAtDesc(owner.getOrganizationId()).stream()
                .map(this::view).toList();
    }

    /** Révocation immédiate : la clé est refusée dès la requête suivante (RG-B2B-04). Idempotente. */
    public ApiKeyView revoke(UUID userId, UUID keyId) {
        Customer owner = access.requireOwner(userId);
        ApiKey key = keys.findByOrganizationIdAndId(owner.getOrganizationId(), keyId)
                .orElseThrow(() -> new NotFoundException("Clé d'API introuvable"));
        key.revoke(clock.instant());
        events.publishEvent(new AuditRecord(null, owner.getUserId(), "B2B_API_KEY_REVOKED", "API_KEY", key.getId(),
                Map.of("organizationId", owner.getOrganizationId())));
        return view(key);
    }

    // ---------------------------------------------------------------- Authentification (filtre de sécurité)

    /**
     * Vérifie une clé présentée dans l'en-tête {@code X-Api-Key}. Le message d'échec est identique pour une clé
     * inconnue, révoquée ou expirée (pas d'indice pour un attaquant).
     */
    public Authentication authenticate(String rawKey, String method, String path) {
        if (rawKey == null || !rawKey.startsWith(KEY_PREFIX) || rawKey.length() > 100) {
            return new Authentication(null, "INVALID_API_KEY", 0);
        }
        Instant now = clock.instant();
        Optional<ApiKey> found = keys.findByKeyHash(B2bRules.sha256(rawKey));
        if (found.isEmpty() || !found.get().isUsableAt(now)) {
            return new Authentication(null, "INVALID_API_KEY", 0);
        }
        ApiKey key = found.get();
        long retryAfter = rateLimiter.tryAcquire(key.getId(), key.getRateLimitPerMinute(), now);
        if (retryAfter > 0) {
            return new Authentication(null, "RATE_LIMITED", retryAfter);
        }
        keys.recordCall(key.getId(), now);
        events.publishEvent(new AuditRecord(null, null, "B2B_API_CALL", "API_KEY", key.getId(),
                Map.of("organizationId", key.getOrganizationId(), "method", method, "path", truncate(path))));
        return new Authentication(new ApiKeyPrincipal(key.getId(), key.getOrganizationId(), scopes(key)), null, 0);
    }

    // ---------------------------------------------------------------- Interne

    static Set<String> validateScopes(List<String> scopes) {
        if (scopes == null || scopes.isEmpty()) {
            throw new DomainException("API_SCOPES_REQUIRED", "Choisissez au moins un droit pour la clé");
        }
        Set<String> granted = new LinkedHashSet<>();
        for (String scope : scopes) {
            if (!ApiScopes.ALL.contains(scope)) {
                throw new DomainException("API_SCOPE_UNKNOWN", "Droit inconnu : " + scope);
            }
            granted.add(scope);
        }
        return granted;
    }

    private static Set<String> scopes(ApiKey key) {
        return Set.of(JSON.readValue(key.getScopes(), String[].class));
    }

    private ApiKeyView view(ApiKey k) {
        return new ApiKeyView(k.getId(), k.getName(), k.getKeyPrefix(), List.copyOf(scopes(k)),
                k.getRateLimitPerMinute(), k.getExpiresAt(), k.getRevokedAt(), k.getLastUsedAt(), k.getCallCount(),
                k.statusAt(clock.instant()), k.getCreatedAt());
    }

    private static String randomHex(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    private static String randomToken() {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String truncate(String path) {
        if (path == null) {
            return "";
        }
        return path.length() > 200 ? path.substring(0, 200) : path;
    }
}
