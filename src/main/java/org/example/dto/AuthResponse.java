package org.example.dto;

public record AuthResponse(String token, UserView user) {
}
