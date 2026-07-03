package org.example.auth;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.example.config.AppConfig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Relies on TOKEN_SECRET being provided as a system property by the surefire
 * config so {@link AppConfig} resolves the same secret used to sign fixtures.
 */
class JwtTokenValidatorTest {

    private static SecretKey key;
    private static JwtTokenValidator validator;

    @BeforeAll
    static void setUp() {
        byte[] secret = AppConfig.get().getTokenSecret().getBytes(StandardCharsets.UTF_8);
        key = Keys.hmacShaKeyFor(secret);
        validator = new JwtTokenValidator();
    }

    private static String sign(SecretKey k, Date expiry) {
        var builder = Jwts.builder()
                .subject("alice@example.com")
                .claim("name", "Alice")
                .claim("email", "alice@example.com");
        if (expiry != null) {
            builder.expiration(expiry);
        }
        return builder.signWith(k).compact();
    }

    @Test
    void validTokenReturnsAuthInfoWithSubjectAndClaims() {
        AuthInfo auth = validator.validate(sign(key, null));
        assertNotNull(auth);
        assertEquals("alice@example.com", auth.getSubject());
        assertEquals("Alice", auth.getName());
        assertEquals("alice@example.com", auth.getEmail());
        assertEquals("Alice", auth.getKeys().get("name"));
    }

    @Test
    void createTokenRoundTripsThroughValidate() {
        String token = validator.createToken("bob@example.com",
                Map.of("name", "Bob", "email", "bob@example.com"), 3_600_000L);
        AuthInfo auth = validator.validate(token);
        assertNotNull(auth);
        assertEquals("bob@example.com", auth.getSubject());
        assertEquals("Bob", auth.getName());
        assertEquals("bob@example.com", auth.getEmail());
    }

    @Test
    void createTokenWithZeroTtlHasNoExpiryAndStaysValid() {
        String token = validator.createToken("no-exp@example.com", Map.of(), 0);
        AuthInfo auth = validator.validate(token);
        assertNotNull(auth);
        assertEquals("no-exp@example.com", auth.getSubject());
        assertNull(auth.get("exp"));
    }

    @Test
    void createdTokenExpiresAndIsThenRejected() throws InterruptedException {
        String token = validator.createToken("temp@example.com", Map.of(), 1); // 1ms TTL
        Thread.sleep(50); // let the expiry pass
        assertNull(validator.validate(token));
    }

    @Test
    void expiredTokenReturnsNull() {
        String expired = sign(key, new Date(1_000L)); // long in the past
        assertNull(validator.validate(expired));
    }

    @Test
    void tamperedTokenReturnsNull() {
        String token = sign(key, null);
        String tampered = token.substring(0, token.length() - 1)
                + (token.endsWith("a") ? "b" : "a");
        assertNull(validator.validate(tampered));
    }

    @Test
    void wrongSecretSignatureReturnsNull() {
        SecretKey other = Keys.hmacShaKeyFor(
                "a-completely-different-secret-of-32b!!".getBytes(StandardCharsets.UTF_8));
        assertNull(validator.validate(sign(other, null)));
    }

    @Test
    void nullBlankAndGarbageReturnNull() {
        assertNull(validator.validate(null));
        assertNull(validator.validate(""));
        assertNull(validator.validate("   "));
        assertNull(validator.validate("not.a.jwt"));
    }
}
