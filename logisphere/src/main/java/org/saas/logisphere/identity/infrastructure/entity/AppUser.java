package org.saas.logisphere.identity.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Compte global (client, employé transporteur, chauffeur). L'authentification est gérée par le backend :
 * seul le hachage BCrypt du mot de passe est stocké. Après trop d'échecs, le compte est verrouillé
 * temporairement. L'appartenance à un transporteur est portée par le module tenant (Employee).
 */
@Entity
@Table(name = "app_user", schema = "identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppUser extends AuditableEntity {

    private static final Set<String> SUPPORTED_LOCALES = Set.of("fr", "ar", "en");

    /** Sujet d'un fournisseur OIDC externe, si un jour la connexion est déléguée. Nul aujourd'hui. */
    @Column(name = "subject", unique = true, length = 255)
    private String subject;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Column(name = "phone", unique = true, length = 30)
    private String phone;

    @Column(name = "first_name", length = 100)
    private String firstName;

    @Column(name = "last_name", length = 100)
    private String lastName;

    @Column(name = "locale", nullable = false, length = 10)
    private String locale;

    @Column(name = "mfa_enabled", nullable = false)
    private boolean mfaEnabled;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "phone_verified_at")
    private Instant phoneVerifiedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UserStatus status;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    private AppUser(String email, String locale, UserStatus status) {
        super(Ids.newId());
        this.email = normalizeEmail(email);
        this.locale = requireLocale(locale);
        this.status = status;
    }

    /** Inscription directe : compte actif avec mot de passe. */
    public static AppUser registerWithPassword(String email, String passwordHash, String firstName, String lastName,
                                               String phone, String locale) {
        AppUser user = new AppUser(email, locale, UserStatus.ACTIVE);
        user.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        user.firstName = firstName;
        user.lastName = lastName;
        user.phone = blankToNull(phone);
        return user;
    }

    /** Invitation (employé, collaborateur B2B, administrateur provisionné) : pas encore de mot de passe. */
    public static AppUser invite(String email, String locale) {
        return new AppUser(email, locale, UserStatus.INVITED);
    }

    public static String normalizeEmail(String email) {
        Objects.requireNonNull(email, "email");
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new DomainException("Email invalide : " + email);
        }
        return normalized;
    }

    /** Activation d'un compte invité : l'utilisateur choisit son mot de passe (prouve aussi son email). */
    public void activate(String passwordHash, String firstName, String lastName, Instant at) {
        if (status != UserStatus.INVITED) {
            throw new DomainException("Compte déjà activé");
        }
        status = LifecycleStatus.transition(status, UserStatus.ACTIVE);
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.firstName = firstName;
        this.lastName = lastName;
        this.emailVerifiedAt = at;
    }

    /** Le compte peut-il se connecter maintenant ? (actif, avec mot de passe, pas verrouillé temporairement) */
    public boolean canAuthenticate(Instant now) {
        return status == UserStatus.ACTIVE && passwordHash != null && (lockedUntil == null || !now.isBefore(lockedUntil));
    }

    public void recordSuccessfulLogin(Instant now) {
        failedLoginAttempts = 0;
        lockedUntil = null;
        lastLoginAt = now;
    }

    /** Échec de connexion : après {@code maxAttempts} échecs, verrouillage pendant {@code lockDuration}. */
    public void recordFailedLogin(Instant now, int maxAttempts, Duration lockDuration) {
        failedLoginAttempts++;
        if (failedLoginAttempts >= maxAttempts) {
            lockedUntil = now.plus(lockDuration);
            failedLoginAttempts = 0;
        }
    }

    public void changePassword(String newPasswordHash) {
        if (status != UserStatus.ACTIVE) {
            throw new DomainException("Compte inactif");
        }
        this.passwordHash = Objects.requireNonNull(newPasswordHash, "passwordHash");
    }

    public void updateProfile(String firstName, String lastName, String phone, String locale) {
        this.firstName = firstName;
        this.lastName = lastName;
        if (!Objects.equals(blankToNull(phone), this.phone)) {
            this.phone = blankToNull(phone);
            this.phoneVerifiedAt = null;
        }
        this.locale = requireLocale(locale);
    }

    public void markEmailVerified(Instant at) {
        this.emailVerifiedAt = Objects.requireNonNull(at);
    }

    public void enableMfa() {
        this.mfaEnabled = true;
    }

    public void lock() {
        status = LifecycleStatus.transition(status, UserStatus.LOCKED);
    }

    public void disable() {
        status = LifecycleStatus.transition(status, UserStatus.DISABLED);
    }

    private static String requireLocale(String locale) {
        String value = locale == null || locale.isBlank() ? "fr" : locale.toLowerCase(Locale.ROOT);
        if (!SUPPORTED_LOCALES.contains(value)) {
            throw new DomainException("Langue non prise en charge : " + locale);
        }
        return value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
