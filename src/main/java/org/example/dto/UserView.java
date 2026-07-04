package org.example.dto;

import org.example.model.User;

public record UserView(String id, String name, String email) {

    public static UserView of(User user) {
        return new UserView(user.id(), user.name(), user.email());
    }
}
