package org.example.auth;

import java.util.Map;

public interface TokenValidator {
    AuthInfo validate(String token);
    String createToken(String subject, Map<String, Object> claims, long ttlMillis);
}
