package org.example.auth;

import java.util.Map;


public class AuthInfo {

    private final String subject;
    private final Map<String, Object> keys;

    public AuthInfo(String subject, Map<String, Object> keys) {
        this.subject = subject;
        this.keys = keys == null ? Map.of() : Map.copyOf(keys);
    }

    /** The JWT subject ("sub") — a unique principal identifier (e.g. email). */
    public String getSubject() {
        return subject;
    }

    public Map<String, Object> getKeys() {
        return keys;
    }

    public Object get(String claim) {
        return keys.get(claim);
    }

    /** Convenience accessor for the "name" claim. */
    public String getName() {
        Object name = keys.get("name");
        return name == null ? null : name.toString();
    }

    /** Convenience accessor for the "email" claim. */
    public String getEmail() {
        Object email = keys.get("email");
        return email == null ? null : email.toString();
    }
}
