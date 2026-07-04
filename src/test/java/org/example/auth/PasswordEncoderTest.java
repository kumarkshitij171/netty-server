package org.example.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordEncoderTest {

    @Test
    void hashIsNotThePlainTextPassword() {
        String hash = PasswordEncoder.hash("s3cr3t-pass");
        assertNotEquals("s3cr3t-pass", hash);
        assertTrue(hash.startsWith("$2a$"));
    }

    @Test
    void matchesReturnsTrueForCorrectPassword() {
        String hash = PasswordEncoder.hash("s3cr3t-pass");
        assertTrue(PasswordEncoder.matches("s3cr3t-pass", hash));
    }

    @Test
    void matchesReturnsFalseForWrongPassword() {
        String hash = PasswordEncoder.hash("s3cr3t-pass");
        assertFalse(PasswordEncoder.matches("wrong", hash));
    }

    @Test
    void hashIsSaltedSoTwoHashesDifferButBothMatch() {
        String first = PasswordEncoder.hash("same-password");
        String second = PasswordEncoder.hash("same-password");
        assertNotEquals(first, second);
        assertTrue(PasswordEncoder.matches("same-password", first));
        assertTrue(PasswordEncoder.matches("same-password", second));
    }

    @Test
    void matchesReturnsFalseForNullBlankOrGarbageHash() {
        assertFalse(PasswordEncoder.matches(null, "$2a$12$abc"));
        assertFalse(PasswordEncoder.matches("pw", null));
        assertFalse(PasswordEncoder.matches("pw", ""));
        assertFalse(PasswordEncoder.matches("pw", "not-a-bcrypt-hash"));
    }
}
