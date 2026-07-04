package org.example.repository;

import org.example.model.User;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** In-memory {@link UserRepository} stand-in so the service layer can be tested without a database. */
public class InMemoryUserRepository extends UserRepository {

    private final Map<String, User> byEmail = new LinkedHashMap<>();

    @Override
    public List<User> findAll() {
        return new ArrayList<>(byEmail.values());
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return Optional.ofNullable(byEmail.get(email));
    }

    @Override
    public boolean existsByEmail(String email) {
        return byEmail.containsKey(email);
    }

    @Override
    public String create(String name, String email, String passwordHash) {
        String id = UUID.randomUUID().toString();
        byEmail.put(email, new User(id, name, email, passwordHash));
        return id;
    }
}
