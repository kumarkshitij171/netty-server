package org.example.auth;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthInfoTest {

    @Test
    void exposesSubjectAndClaims() {
        AuthInfo info = new AuthInfo("alice@example.com",
                Map.of("name", "Alice", "email", "alice@example.com"));
        assertEquals("alice@example.com", info.getSubject());
        assertEquals("Alice", info.getName());
        assertEquals("alice@example.com", info.getEmail());
        assertEquals("Alice", info.get("name"));
    }

    @Test
    void nullClaimsBecomeEmptyMap() {
        AuthInfo info = new AuthInfo("bob", null);
        assertNull(info.getName());
        assertNull(info.getEmail());
        assertNull(info.get("anything"));
        assertEquals(0, info.getKeys().size());
    }

    @Test
    void keysAreImmutableAndDefensivelyCopied() {
        Map<String, Object> source = new HashMap<>();
        source.put("name", "Carol");
        AuthInfo info = new AuthInfo("carol", source);

        source.put("name", "mutated"); // must not leak into AuthInfo
        assertEquals("Carol", info.getName());

        assertThrows(UnsupportedOperationException.class,
                () -> info.getKeys().put("x", "y"));
    }
}
