package ai.gradpath.backend.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.gradpath.backend.entity.UserRole;
import io.jsonwebtoken.Claims;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String VALID_SECRET = "fUPndQqe2ovR53xoEL6z82ZAVHgxAfHirknLaDx5p0k=";
    private static final String OTHER_VALID_SECRET = "R2wJ8n5vQwqk3hT1mYbF9pXeZs7Ld0AoUiCjNtVrKgI=";
    private static final String SHORT_BUT_VALID_BASE64_SECRET = "c2hvcnQ="; // Base64("short"), 5 bytes

    @Test
    void issueAccessToken_thenParseAndValidate_returnsMatchingClaims() {
        JwtService jwtService = new JwtService(VALID_SECRET, 900, Clock.systemUTC());
        UUID userId = UUID.randomUUID();

        String token = jwtService.issueAccessToken(userId, "student@example.com", UserRole.STUDENT);
        Optional<Claims> claims = jwtService.parseAndValidate(token);

        assertTrue(claims.isPresent());
        assertEquals(userId.toString(), claims.get().getSubject());
        assertEquals("student@example.com", claims.get().get("email", String.class));
        assertEquals("STUDENT", claims.get().get("role", String.class));
    }

    @Test
    void parseAndValidate_returnsEmpty_forTamperedSignature() {
        JwtService issuer = new JwtService(VALID_SECRET, 900, Clock.systemUTC());
        JwtService verifier = new JwtService(OTHER_VALID_SECRET, 900, Clock.systemUTC());

        String token = issuer.issueAccessToken(UUID.randomUUID(), "student@example.com", UserRole.STUDENT);

        assertTrue(verifier.parseAndValidate(token).isEmpty());
    }

    @Test
    void parseAndValidate_returnsEmpty_forExpiredToken() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        JwtService jwtService = new JwtService(VALID_SECRET, 900, clock);

        String token = jwtService.issueAccessToken(UUID.randomUUID(), "student@example.com", UserRole.STUDENT);
        clock.advance(Duration.ofMinutes(16));

        assertTrue(jwtService.parseAndValidate(token).isEmpty());
    }

    @Test
    void parseAndValidate_returnsEmpty_forMalformedToken() {
        JwtService jwtService = new JwtService(VALID_SECRET, 900, Clock.systemUTC());

        assertTrue(jwtService.parseAndValidate("this is not a valid jwt token at all").isEmpty());
    }

    @Test
    void constructor_throwsIllegalStateException_whenSecretIsNull() {
        assertThrows(IllegalStateException.class, () -> new JwtService(null, 900, Clock.systemUTC()));
    }

    @Test
    void constructor_throwsIllegalStateException_whenSecretIsBlank() {
        assertThrows(IllegalStateException.class, () -> new JwtService("   ", 900, Clock.systemUTC()));
    }

    @Test
    void constructor_throwsIllegalStateException_whenSecretIsNotValidBase64() {
        assertThrows(
            IllegalStateException.class,
            () -> new JwtService("not valid base64 content!!", 900, Clock.systemUTC())
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenDecodedKeyTooShortForHs256() {
        assertThrows(
            IllegalStateException.class,
            () -> new JwtService(SHORT_BUT_VALID_BASE64_SECRET, 900, Clock.systemUTC())
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenAccessTokenTtlIsZeroOrNegative() {
        assertThrows(IllegalStateException.class, () -> new JwtService(VALID_SECRET, 0, Clock.systemUTC()));
    }

    @Test
    void constructor_throwsIllegalStateException_whenClockIsNull() {
        assertThrows(IllegalStateException.class, () -> new JwtService(VALID_SECRET, 900, null));
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
