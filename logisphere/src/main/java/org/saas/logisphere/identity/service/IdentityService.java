package org.saas.logisphere.identity.service;

import org.saas.logisphere.shared.domain.NotFoundException;

import org.saas.logisphere.identity.dto.AuthTokens;
import org.saas.logisphere.identity.dto.InvitedUser;
import org.saas.logisphere.identity.dto.NewUser;
import org.saas.logisphere.identity.dto.UserView;

import org.saas.logisphere.identity.dto.UserActivated;
import org.saas.logisphere.identity.dto.UserRegistered;
import org.saas.logisphere.identity.infrastructure.entity.AppUser;
import org.saas.logisphere.identity.infrastructure.entity.OneTimeToken;
import org.saas.logisphere.identity.infrastructure.entity.RefreshToken;
import org.saas.logisphere.identity.infrastructure.entity.TokenPurpose;
import org.saas.logisphere.identity.config.AuthenticationPolicy;
import org.saas.logisphere.identity.infrastructure.repository.AppUserRepository;
import org.saas.logisphere.identity.infrastructure.repository.OneTimeTokenRepository;
import org.saas.logisphere.identity.infrastructure.repository.RefreshTokenRepository;
import org.saas.logisphere.shared.domain.AuthenticationFailedException;
import org.saas.logisphere.shared.domain.ConflictException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Service du module identity : authentification, compte courant, et création/invitation de comptes
 * (méthodes {@code registerUser}, {@code inviteUser}, {@code findUser(s)} appelées par tenant, customer et carrier).
 */
@Service
@Transactional
public class IdentityService {

    private static final String INVALID_CREDENTIALS = "Email ou mot de passe incorrect";

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final OneTimeTokenRepository oneTimeTokens;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokenService;
    private final ActivationLinkSender activationLinkSender;
    private final ApplicationEventPublisher events;
    private final AuthenticationPolicy policy;
    private final Clock clock;
    private final PasswordPolicy domain = new PasswordPolicy();
    /** Hachage factice : on vérifie toujours un mot de passe, même si l'email n'existe pas (temps constant). */
    private final String dummyHash;

    IdentityService(AppUserRepository users, RefreshTokenRepository refreshTokens,
                               OneTimeTokenRepository oneTimeTokens, PasswordEncoder passwordEncoder,
                               AccessTokenService accessTokenService, ActivationLinkSender activationLinkSender,
                               ApplicationEventPublisher events, AuthenticationPolicy policy, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.oneTimeTokens = oneTimeTokens;
        this.passwordEncoder = passwordEncoder;
        this.accessTokenService = accessTokenService;
        this.activationLinkSender = activationLinkSender;
        this.events = events;
        this.policy = policy;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("timing-protection-" + UUID.randomUUID());
    }

    // ---------------------------------------------------------------- Appelé par les autres modules
    public UUID registerUser(NewUser request) {
        String email = AppUser.normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new ConflictException("Un compte existe déjà avec cet email");
        }

        domain.validatePassword(request.password(), email);
        AppUser user = users.save(AppUser.registerWithPassword(email, passwordEncoder.encode(request.password()),
                request.firstName(), request.lastName(), request.phone(), request.locale()));
        events.publishEvent(new UserRegistered(user.getId(), user.getEmail(), clock.instant()));
        return user.getId();
    }
    public InvitedUser inviteUser(String rawEmail, String locale) {
        String email = AppUser.normalizeEmail(rawEmail);
        Optional<AppUser> existing = users.findByEmail(email);
        if (existing.isPresent()) {
            return new InvitedUser(existing.get().getId(), false);
        }
        AppUser user = users.save(AppUser.invite(email, locale));
        Instant expiresAt = clock.instant().plus(policy.activationTokenTtl());
        String rawToken = SecureTokens.generate();
        oneTimeTokens.save(OneTimeToken.issue(user.getId(), SecureTokens.sha256(rawToken),
                TokenPurpose.ACCOUNT_ACTIVATION, expiresAt));
        activationLinkSender.sendActivationLink(email, rawToken, expiresAt);
        return new InvitedUser(user.getId(), true);
    }

    @Transactional(readOnly = true)
    public Optional<UserView> findUser(UUID userId) {
        return users.findById(userId).map(IdentityService::view);
    }

    @Transactional(readOnly = true)
    public List<UserView> findUsers(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        return users.findAllById(userIds).stream().map(IdentityService::view).toList();
    }

    // ---------------------------------------------------------------- Authentification

    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public AuthTokens login(String rawEmail, String password) {
        Instant now = clock.instant();
        Optional<AppUser> candidate = safeNormalize(rawEmail).flatMap(users::findByEmail);
        if (candidate.isEmpty()) {
            passwordEncoder.matches(password, dummyHash);
            throw new AuthenticationFailedException(INVALID_CREDENTIALS);
        }
        AppUser user = candidate.get();
        if (!user.canAuthenticate(now)) {
            passwordEncoder.matches(password, dummyHash);
            throw new AuthenticationFailedException(INVALID_CREDENTIALS);
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            user.recordFailedLogin(now, policy.maxFailedLogins(), policy.lockDuration());
            throw new AuthenticationFailedException(INVALID_CREDENTIALS);
        }
        user.recordSuccessfulLogin(now);
        return issueTokens(user, now);
    }

    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public AuthTokens refresh(String rawRefreshToken) {
        Instant now = clock.instant();
        RefreshToken current = refreshTokens.findByTokenHash(SecureTokens.sha256(rawRefreshToken))
                .orElseThrow(() -> new AuthenticationFailedException("Session expirée"));
        if (current.isRevoked()) {
            // Jeton déjà utilisé : probable vol. On ferme toutes les sessions de l'utilisateur.
            refreshTokens.revokeAllForUser(current.getUserId(), now);
            throw new AuthenticationFailedException("Session expirée");
        }
        if (current.isExpiredAt(now)) {
            throw new AuthenticationFailedException("Session expirée");
        }
        AppUser user = users.findById(current.getUserId())
                .filter(u -> u.canAuthenticate(now))
                .orElseThrow(() -> new AuthenticationFailedException("Session expirée"));
        Issued issued = issue(user, now);
        current.revoke(now, issued.refreshTokenId());
        return issued.tokens();
    }
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHash(SecureTokens.sha256(rawRefreshToken))
                .ifPresent(token -> token.revoke(clock.instant(), null));
    }
    public AuthTokens activate(String rawToken, String password, String firstName, String lastName) {
        Instant now = clock.instant();
        OneTimeToken token = oneTimeTokens.findByTokenHash(SecureTokens.sha256(rawToken))
                .orElseThrow(() -> new AuthenticationFailedException("Lien invalide ou expiré"));
        token.consume(TokenPurpose.ACCOUNT_ACTIVATION, now);
        AppUser user = users.findById(token.getUserId())
                .orElseThrow(() -> new AuthenticationFailedException("Lien invalide ou expiré"));
        domain.validatePassword(password, user.getEmail());
        user.activate(passwordEncoder.encode(password), firstName, lastName, now);
        user.recordSuccessfulLogin(now);
        events.publishEvent(new UserActivated(user.getId(), user.getEmail(), now));
        return issueTokens(user, now);
    }

    // ---------------------------------------------------------------- Compte courant

    @Transactional(readOnly = true)
    public UserView me(UUID userId) {
        return view(requireUser(userId));
    }
    public UserView updateProfile(UUID userId, String firstName, String lastName, String phone, String locale) {
        AppUser user = requireUser(userId);
        user.updateProfile(firstName, lastName, phone, locale);
        return view(user);
    }
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        AppUser user = requireUser(userId);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new AuthenticationFailedException("Mot de passe actuel incorrect");
        }
        domain.validatePassword(newPassword, user.getEmail());
        user.changePassword(passwordEncoder.encode(newPassword));
        refreshTokens.revokeAllForUser(userId, clock.instant());
    }

    // ---------------------------------------------------------------- Interne

    private AuthTokens issueTokens(AppUser user, Instant now) {
        return issue(user, now).tokens();
    }

    /** Émet un JWT d'accès et un nouveau jeton de rafraîchissement (seule son empreinte est stockée). */
    private Issued issue(AppUser user, Instant now) {
        AccessTokenService.AccessToken access = accessTokenService.issue(user.getId(), user.getEmail());
        String rawRefresh = SecureTokens.generate();
        Instant refreshExpiresAt = now.plus(policy.refreshTokenTtl());
        RefreshToken stored = refreshTokens.save(
                RefreshToken.issue(user.getId(), SecureTokens.sha256(rawRefresh), refreshExpiresAt));
        return new Issued(new AuthTokens("Bearer", access.value(), access.expiresAt(), rawRefresh, refreshExpiresAt),
                stored.getId());
    }

    private record Issued(AuthTokens tokens, UUID refreshTokenId) {
    }

    private AppUser requireUser(UUID userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("Introuvable : " + userId));
    }

    private static Optional<String> safeNormalize(String email) {
        try {
            return Optional.of(AppUser.normalizeEmail(email));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static UserView view(AppUser u) {
        return new UserView(u.getId(), u.getEmail(), u.getFirstName(), u.getLastName(), u.getPhone(), u.getLocale(),
                u.getStatus().name());
    }
}
