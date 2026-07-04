package org.example.service;

import org.example.auth.AuthInfo;
import org.example.auth.JwtTokenValidator;
import org.example.auth.PasswordEncoder;
import org.example.auth.TokenValidator;
import org.example.dto.AuthResponse;
import org.example.dto.LoginRequest;
import org.example.dto.RegisterRequest;
import org.example.dto.UserView;
import org.example.exception.DuplicateEmailException;
import org.example.exception.InvalidCredentialsException;
import org.example.model.User;
import org.example.repository.InMemoryUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Relies on TOKEN_SECRET being provided as a system property by the surefire config so the real
 * {@link JwtTokenValidator} can sign and validate tokens.
 */
class UserServiceTest {

    private InMemoryUserRepository repository;
    private TokenValidator tokenValidator;
    private UserService userService;

    @BeforeEach
    void setUp() {
        repository = new InMemoryUserRepository();
        tokenValidator = new JwtTokenValidator();
        userService = new UserService(repository, tokenValidator);
    }

    @Test
    void registerCreatesUserAndReturnsValidToken() {
        AuthResponse response = userService.register(new RegisterRequest("Alice", "alice@example.com", "pw-123456"));

        assertNotNull(response.token());
        assertEquals("alice@example.com", response.user().email());
        assertEquals("Alice", response.user().name());
        assertNotNull(response.user().id());

        AuthInfo auth = tokenValidator.validate(response.token());
        assertNotNull(auth);
        assertEquals("alice@example.com", auth.getSubject());
        assertEquals("Alice", auth.getName());
    }

    @Test
    void registerStoresBcryptHashNotPlainTextPassword() {
        userService.register(new RegisterRequest("Alice", "alice@example.com", "pw-123456"));

        User stored = repository.findByEmail("alice@example.com").orElseThrow();
        assertNotEquals("pw-123456", stored.passwordHash());
        assertTrue(PasswordEncoder.matches("pw-123456", stored.passwordHash()));
    }

    @Test
    void registerRejectsDuplicateEmail() {
        userService.register(new RegisterRequest("Alice", "alice@example.com", "pw-123456"));

        assertThrows(DuplicateEmailException.class,
                () -> userService.register(new RegisterRequest("Alice2", "alice@example.com", "other-pw")));
    }

    @Test
    void loginSucceedsWithCorrectCredentials() {
        userService.register(new RegisterRequest("Alice", "alice@example.com", "pw-123456"));

        AuthResponse response = userService.login(new LoginRequest("alice@example.com", "pw-123456"));

        assertNotNull(response.token());
        assertEquals("alice@example.com", response.user().email());
    }

    @Test
    void loginFailsWithWrongPassword() {
        userService.register(new RegisterRequest("Alice", "alice@example.com", "pw-123456"));

        assertThrows(InvalidCredentialsException.class,
                () -> userService.login(new LoginRequest("alice@example.com", "wrong-pw")));
    }

    @Test
    void loginFailsForUnknownEmail() {
        assertThrows(InvalidCredentialsException.class,
                () -> userService.login(new LoginRequest("nobody@example.com", "pw-123456")));
    }

    @Test
    void listUsersReturnsPublicViewsWithoutPasswordHash() {
        userService.register(new RegisterRequest("Alice", "alice@example.com", "pw-123456"));
        userService.register(new RegisterRequest("Bob", "bob@example.com", "pw-654321"));

        List<UserView> users = userService.listUsers();

        assertEquals(2, users.size());
        assertEquals("alice@example.com", users.get(0).email());
        assertEquals("bob@example.com", users.get(1).email());
    }
}
