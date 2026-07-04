package org.example.repository;

import org.example.db.Db;
import org.example.db.RowMapper;
import org.example.model.User;

import java.util.List;
import java.util.Optional;

public class UserRepository {

    private static final RowMapper<User> USER_MAPPER = rs -> new User(
            rs.getString("id"),
            rs.getString("name"),
            rs.getString("email"),
            rs.getString("password_hash"));

    public List<User> findAll() {
        return Db.query("SELECT id, name, email, password_hash FROM users ORDER BY created_at", USER_MAPPER);
    }

    public Optional<User> findByEmail(String email) {
        return Db.queryOne("SELECT id, name, email, password_hash FROM users WHERE email = ?", USER_MAPPER, email);
    }

    public boolean existsByEmail(String email) {
        return Db.queryOne("SELECT 1 FROM users WHERE email = ?", rs -> true, email).isPresent();
    }

    public String create(String name, String email, String passwordHash) {
        return Db.queryOne(
                "INSERT INTO users (name, email, password_hash) VALUES (?, ?, ?) RETURNING id",
                rs -> rs.getString("id"),
                name, email, passwordHash)
                .orElseThrow(() -> new IllegalStateException("insert returned no id"));
    }
}
