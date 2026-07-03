package org.example.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.example.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;


public class JwtTokenValidator implements TokenValidator {

    private static final Logger LOG = LoggerFactory.getLogger(JwtTokenValidator.class);

    private final SecretKey key;

    public JwtTokenValidator() {
        byte[] secretBytes = AppConfig.get().getTokenSecret().getBytes(StandardCharsets.UTF_8);
        // Throws WeakKeyException if the secret is shorter than 256 bits (32 bytes).
        this.key = Keys.hmacShaKeyFor(secretBytes);
    }

    @Override
    public AuthInfo validate(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            Map<String, Object> keys = new HashMap<>();
            claims.forEach((k, v) -> {
                if (v != null) {
                    keys.put(k, v);
                }
            });
            return new AuthInfo(claims.getSubject(), keys);
        } catch (JwtException | IllegalArgumentException e) {
            LOG.warn("JWT validation failed: {}", e.getMessage());
            return null;
        }
    }

    @Override
    public String createToken(String subject, Map<String, Object> claims, long ttlMillis) {
        long now = System.currentTimeMillis();
        var builder = Jwts.builder()
                .subject(subject)
                .issuedAt(new Date(now));
        if (claims != null && !claims.isEmpty()) {
            builder.claims(claims);
            builder.subject(subject);
        }
        if (ttlMillis > 0) {
            builder.expiration(new Date(now + ttlMillis));
        }
        return builder.signWith(key).compact();
    }

    public static void main(String[] args) {
        String name = args.length > 0 ? args[0] : "kshitij";
        String email = args.length > 1 ? args[1] : "kshitij@example.com";
        long ttlMillis = args.length > 2 ? Long.parseLong(args[2]) : 3_600_000L; // 1h default

        Map<String, Object> payload = Map.of("name", name, "email", email);
        String token = new JwtTokenValidator().createToken(email, payload, ttlMillis);
        System.out.println(token);
    }
}
