package org.saas.logisphere.identity.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.identity.dto.NewUser;
import org.saas.logisphere.identity.dto.UserRegistered;
import org.saas.logisphere.identity.infrastructure.entity.AppUser;
import org.saas.logisphere.identity.infrastructure.entity.OneTimeToken;
import org.saas.logisphere.identity.infrastructure.entity.RefreshToken;
import org.saas.logisphere.identity.infrastructure.repository.AppUserRepository;
import org.saas.logisphere.identity.infrastructure.repository.OneTimeTokenRepository;
import org.saas.logisphere.identity.infrastructure.repository.RefreshTokenRepository;
import org.saas.logisphere.shared.domain.AuthenticationFailedException;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.identity.config.AuthenticationPolicy;
import org.saas.logisphere.identity.dto.AuthTokens;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Logique d'authentification avec dépôts simulés (aucune base, aucun réseau). */
class IdentityServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final OneTimeTokenRepository oneTimeTokens = mock(OneTimeTokenRepository.class);
    private final ActivationLinkSender activationLinks = mock(ActivationLinkSender.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    // Coût BCrypt minimal pour garder les tests rapides.
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final Map<String, RefreshToken> storedRefreshTokens = new HashMap<>();
    private final Map<String, OneTimeToken> storedOneTimeTokens = new HashMap<>();
    private IdentityService service;

    @BeforeEach
    void setUp() {
        AccessTokenService issuer = mock(AccessTokenService.class);
        when(issuer.issue(any(UUID.class), anyString()))
                .thenAnswer(inv -> new AccessTokenService.AccessToken("jwt-" + inv.getArgument(0), NOW.plusSeconds(900)));
        AuthenticationPolicy policy = new AuthenticationPolicy(Duration.ofMinutes(15), Duration.ofDays(30),
                Duration.ofDays(7), 5, Duration.ofMinutes(15));
        service = new IdentityService(users, refreshTokens, oneTimeTokens, encoder, issuer,
                activationLinks, events, policy, Clock.fixed(NOW, ZoneOffset.UTC));

        when(users.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokens.save(any(RefreshToken.class))).thenAnswer(inv -> {
            RefreshToken token = inv.getArgument(0);
            storedRefreshTokens.put(token.getTokenHash(), token);
            return token;
        });
        when(refreshTokens.findByTokenHash(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(storedRefreshTokens.get(inv.<String>getArgument(0))));
        when(oneTimeTokens.save(any(OneTimeToken.class))).thenAnswer(inv -> {
            OneTimeToken token = inv.getArgument(0);
            storedOneTimeTokens.put(token.getTokenHash(), token);
            return token;
        });
        when(oneTimeTokens.findByTokenHash(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(storedOneTimeTokens.get(inv.<String>getArgument(0))));
    }

    private AppUser existingUser(String password) {
        AppUser user = AppUser.registerWithPassword("client@example.ma", encoder.encode(password), "A", "B", null, "fr");
        when(users.findByEmail("client@example.ma")).thenReturn(Optional.of(user));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void registerHashesPasswordAndPublishesEvent() {
        when(users.existsByEmail("nouveau@example.ma")).thenReturn(false);

        service.registerUser(new NewUser("Nouveau@Example.ma", "motdepasse42", "N", "U", null, "fr"));

        verify(users).save(any(AppUser.class));
        verify(events).publishEvent(any(UserRegistered.class));
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(users.existsByEmail("client@example.ma")).thenReturn(true);
        assertThatThrownBy(() -> service.registerUser(
                new NewUser("client@example.ma", "motdepasse42", "A", "B", null, "fr")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void loginReturnsTokensAndStoresOnlyTheRefreshTokenHash() {
        existingUser("motdepasse42");

        AuthTokens tokens = service.login("CLIENT@example.ma", "motdepasse42");

        assertThat(tokens.accessToken()).startsWith("jwt-");
        assertThat(storedRefreshTokens).hasSize(1).doesNotContainKey(tokens.refreshToken());
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameError() {
        AppUser user = existingUser("motdepasse42");

        assertThatThrownBy(() -> service.login("client@example.ma", "mauvais-mdp-1"))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Email ou mot de passe incorrect");
        assertThatThrownBy(() -> service.login("inconnu@example.ma", "motdepasse42"))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Email ou mot de passe incorrect");
        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
    }

    @Test
    void accountIsLockedAfterFiveFailures() {
        existingUser("motdepasse42");
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.login("client@example.ma", "mauvais-mdp-1"))
                    .isInstanceOf(AuthenticationFailedException.class);
        }
        // Même le bon mot de passe est refusé pendant le verrouillage.
        assertThatThrownBy(() -> service.login("client@example.ma", "motdepasse42"))
                .isInstanceOf(AuthenticationFailedException.class);
    }

    @Test
    void refreshRotatesTheToken() {
        existingUser("motdepasse42");
        AuthTokens first = service.login("client@example.ma", "motdepasse42");

        AuthTokens second = service.refresh(first.refreshToken());

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        RefreshToken old = storedRefreshTokens.values().stream().filter(RefreshToken::isRevoked).findFirst().orElseThrow();
        assertThat(old.getReplacedBy()).isNotNull();
    }

    @Test
    void reusingARevokedRefreshTokenRevokesAllSessions() {
        AppUser user = existingUser("motdepasse42");
        AuthTokens first = service.login("client@example.ma", "motdepasse42");
        service.refresh(first.refreshToken());

        assertThatThrownBy(() -> service.refresh(first.refreshToken()))
                .isInstanceOf(AuthenticationFailedException.class);
        verify(refreshTokens).revokeAllForUser(eq(user.getId()), eq(NOW));
    }

    @Test
    void invitationThenActivation() {
        when(users.findByEmail("employe@transport.ma")).thenReturn(Optional.empty());
        String[] link = new String[1];
        org.mockito.Mockito.doAnswer(inv -> {
            link[0] = inv.getArgument(1);
            return null;
        }).when(activationLinks).sendActivationLink(eq("employe@transport.ma"), anyString(), any());

        var invited = service.inviteUser("employe@transport.ma", "fr");
        assertThat(invited.newAccount()).isTrue();
        AppUser saved = AppUser.invite("employe@transport.ma", "fr");
        when(users.findById(any(UUID.class))).thenReturn(Optional.of(saved));

        AuthTokens tokens = service.activate(link[0], "motdepasse42", "Sara", "B");

        assertThat(tokens.accessToken()).isNotBlank();
        assertThat(saved.canAuthenticate(NOW)).isTrue();
        // Le lien est à usage unique.
        assertThatThrownBy(() -> service.activate(link[0], "motdepasse42", "Sara", "B"))
                .isInstanceOf(AuthenticationFailedException.class);
    }

    @Test
    void invitingAnExistingAccountSendsNothing() {
        existingUser("motdepasse42");
        var invited = service.inviteUser("client@example.ma", "fr");
        assertThat(invited.newAccount()).isFalse();
        verify(activationLinks, never()).sendActivationLink(anyString(), anyString(), any());
    }
}
