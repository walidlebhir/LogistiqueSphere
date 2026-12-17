package org.saas.logisphere.identity.service;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.identity.infrastructure.entity.AppUser;
import org.saas.logisphere.identity.infrastructure.entity.UserStatus;
import org.saas.logisphere.shared.domain.DomainException;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppUserTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    @Test
    void emailIsNormalized() {
        AppUser user = AppUser.registerWithPassword("  Walid@Example.COM ", "hash", "W", "E", null, null);
        assertThat(user.getEmail()).isEqualTo("walid@example.com");
        assertThat(user.getLocale()).isEqualTo("fr");
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void invalidEmailIsRejected() {
        assertThatThrownBy(() -> AppUser.invite("pas-un-email", "fr")).isInstanceOf(DomainException.class);
    }

    @Test
    void locksAfterTooManyFailuresThenUnlocksAfterDelay() {
        AppUser user = AppUser.registerWithPassword("a@b.ma", "hash", null, null, null, "fr");
        for (int i = 0; i < 4; i++) {
            user.recordFailedLogin(NOW, 5, Duration.ofMinutes(15));
            assertThat(user.canAuthenticate(NOW)).isTrue();
        }
        user.recordFailedLogin(NOW, 5, Duration.ofMinutes(15));

        assertThat(user.canAuthenticate(NOW.plusSeconds(60))).isFalse();
        assertThat(user.canAuthenticate(NOW.plus(Duration.ofMinutes(15)))).isTrue();
    }

    @Test
    void successfulLoginResetsCounter() {
        AppUser user = AppUser.registerWithPassword("a@b.ma", "hash", null, null, null, "fr");
        user.recordFailedLogin(NOW, 5, Duration.ofMinutes(15));
        user.recordSuccessfulLogin(NOW);
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLastLoginAt()).isEqualTo(NOW);
    }

    @Test
    void invitedUserCannotLoginUntilActivated() {
        AppUser user = AppUser.invite("employe@transport.ma", "ar");
        assertThat(user.canAuthenticate(NOW)).isFalse();

        user.activate("hash", "Sara", "B", NOW);

        assertThat(user.canAuthenticate(NOW)).isTrue();
        assertThat(user.getEmailVerifiedAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> user.activate("autre", "x", "y", NOW)).isInstanceOf(DomainException.class);
    }

    @Test
    void disabledUserCannotLogin() {
        AppUser user = AppUser.registerWithPassword("a@b.ma", "hash", null, null, null, "fr");
        user.disable();
        assertThat(user.canAuthenticate(NOW)).isFalse();
    }

    @Test
    void passwordPolicy() {
        PasswordPolicy policy = new PasswordPolicy();
        policy.validatePassword("motdepasse42", "a@b.ma");
        assertThatThrownBy(() -> policy.validatePassword("court1", "a@b.ma")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> policy.validatePassword("seulementdeslettres", "a@b.ma"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> policy.validatePassword("1234567890", "a@b.ma")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> policy.validatePassword("a".repeat(70) + "123", "a@b.ma"))
                .isInstanceOf(DomainException.class);
    }
}
