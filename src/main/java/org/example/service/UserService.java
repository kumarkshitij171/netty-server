package org.example.service;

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
import org.example.repository.UserRepository;

import java.util.List;
import java.util.Map;

public class UserService {

    private static final long TOKEN_TTL_MILLIS = 3_600_000L;

    private final UserRepository userRepository;
    private final TokenValidator tokenValidator;

    public UserService() {
        this(new UserRepository(), new JwtTokenValidator());
    }

    public UserService(UserRepository userRepository, TokenValidator tokenValidator) {
        this.userRepository = userRepository;
        this.tokenValidator = tokenValidator;
    }

    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new DuplicateEmailException(request.email());
        }
        String passwordHash = PasswordEncoder.hash(request.password());
        String id = userRepository.create(request.name(), request.email(), passwordHash);
        return authResponse(new User(id, request.name(), request.email(), passwordHash));
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .filter(u -> PasswordEncoder.matches(request.password(), u.passwordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        return authResponse(user);
    }

    public List<UserView> listUsers() {
        return userRepository.findAll().stream().map(UserView::of).toList();
    }

    private AuthResponse authResponse(User user) {
        String token = tokenValidator.createToken(
                user.email(),
                Map.of("name", user.name(), "email", user.email()),
                TOKEN_TTL_MILLIS);
        return new AuthResponse(token, UserView.of(user));
    }
}
