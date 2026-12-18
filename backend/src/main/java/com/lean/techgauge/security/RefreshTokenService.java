package com.lean.techgauge.security;

import com.lean.techgauge.user.UserAccountLookup;
import com.lean.techgauge.user.UserAccountReference;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh tokens: random values that are stored only as hashes, valid for {@link #LIFETIME} from the login.
 *
 * <p>Every use replaces the token. A replaced token that comes back after {@link #GRACE_PERIOD} was probably
 * copied, so the whole family is revoked. Within the grace period, for example when two browser tabs refresh at the
 * same moment, the caller gets a new access token without another replacement.
 *
 * <p>A token is also rejected when its user is deactivated, or when it was created before the user's
 * {@code tokensValidFrom} (password change, password reset or deactivation, also if the user was reactivated since).
 */
@Service
class RefreshTokenService {

    static final Duration LIFETIME = Duration.ofHours(8);
    static final Duration GRACE_PERIOD = Duration.ofSeconds(10);

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTES = 32;
    /** Expired tokens are kept one more day, so that late uses are still recognized in the logs. */
    private static final Duration RETENTION = Duration.ofDays(1);

    private final RefreshTokenRepository repository;
    private final UserAccountLookup users;
    private final SecureRandom random = new SecureRandom();

    RefreshTokenService(RefreshTokenRepository repository, UserAccountLookup users) {
        this.repository = repository;
        this.users = users;
    }

    /** Starts a new family, for a login. */
    @Transactional
    public IssuedToken issue(UUID userId) {
        Instant now = Instant.now();
        return save(userId, UUID.randomUUID(), now.plus(LIFETIME), now);
    }

    /**
     * Uses a refresh token.
     *
     * @return empty if the token is unknown, expired, revoked, reused or belongs to a user who may no longer log in
     */
    @Transactional
    public Optional<Rotation> rotate(String rawToken) {
        Optional<RefreshToken> found = repository.findForUpdate(hash(rawToken));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        RefreshToken token = found.get();
        Instant now = Instant.now();
        if (token.getRevokedAt() != null || !token.getExpiresAt().isAfter(now)) {
            return Optional.empty();
        }
        Optional<UserAccountReference> user = users.find(token.getUserId())
                .filter(UserAccountReference::active)
                .filter(candidate -> !token.getCreatedAt().isBefore(candidate.tokensValidFrom()));
        if (user.isEmpty()) {
            return Optional.empty();
        }
        if (token.getUsedAt() != null) {
            if (token.getUsedAt().isAfter(now.minus(GRACE_PERIOD))) {
                return Optional.of(new Rotation(user.get(), null));
            }
            repository.revokeFamily(token.getFamilyId(), now);
            log.warn("Refresh token of user {} was used again after it was replaced; its login is ended",
                    token.getUserId());
            return Optional.empty();
        }
        token.markUsed(now);
        return Optional.of(new Rotation(user.get(), save(token.getUserId(), token.getFamilyId(),
                token.getExpiresAt(), now)));
    }

    /** Ends the login that the token belongs to. Unknown tokens are ignored. */
    @Transactional
    public void revoke(String rawToken) {
        repository.findByTokenHash(hash(rawToken))
                .ifPresent(token -> repository.revokeFamily(token.getFamilyId(), Instant.now()));
    }

    /** Ends the user's other logins, for example after a password change. */
    @Transactional
    public void revokeOtherFamilies(UUID userId, UUID keptFamilyId) {
        repository.revokeOtherFamilies(userId, keptFamilyId, Instant.now());
    }

    /** Daily at 03:30. */
    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public int deleteExpired() {
        int deleted = repository.deleteExpiredBefore(Instant.now().minus(RETENTION));
        log.info("Deleted {} expired refresh tokens", deleted);
        return deleted;
    }

    private IssuedToken save(UUID userId, UUID familyId, Instant expiresAt, Instant now) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        repository.save(new RefreshToken(userId, familyId, hash(rawToken), expiresAt, now));
        return new IssuedToken(rawToken, familyId, expiresAt);
    }

    static String hash(String rawToken) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("SHA-256 is not available", unavailable);
        }
    }

    /** The raw value is only ever sent to the client, in the cookie. */
    record IssuedToken(String value, UUID familyId, Instant expiresAt) {

        @Override
        public String toString() {
            return "IssuedToken[familyId=%s, expiresAt=%s]".formatted(familyId, expiresAt);
        }
    }

    /** {@code next} is null within the grace period: the client keeps the token it already received. */
    record Rotation(UserAccountReference user, IssuedToken next) {
    }
}
