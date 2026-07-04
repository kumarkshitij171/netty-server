package org.example.config;


public record DbSettings(String url, String username, String password, int maxPoolSize, int minIdle) {
}
