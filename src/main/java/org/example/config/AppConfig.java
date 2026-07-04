package org.example.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AppConfig {

    private static final Logger LOG = LoggerFactory.getLogger(AppConfig.class);

    private static final String CONFIG_FILE = "application.yaml";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^:}]+)(?::([^}]*))?}");

    private static final AppConfig INSTANCE = new AppConfig();

    private final String tokenSecret;
    private final String authHeader;
    private final String bearerPrefix;
    private final DbSettings db;

    private AppConfig() {
        Map<String, Object> root = load();

        Map<String, Object> auth = section(root, "auth");
        this.authHeader = resolve(str(auth, "header", "Authorization"));
        this.bearerPrefix = resolve(str(auth, "bearer-prefix", "Bearer "));

        this.tokenSecret = resolve(str(auth, "token-secret"));
        if (System.getenv("TOKEN_SECRET") == null && System.getProperty("TOKEN_SECRET") == null) {
            LOG.warn("TOKEN_SECRET not set; using the built-in default secret from application.yaml. "
                    + "Set the TOKEN_SECRET env var (>= 32 chars) for production.");
        }

        Map<String, Object> dbSection = section(root, "db");
        Map<String, Object> pool = optSection(dbSection, "pool");
        this.db = new DbSettings(
                resolve(str(dbSection, "url")),
                resolve(str(dbSection, "username")),
                resolve(str(dbSection, "password")),
                intVal(pool, "max-size", 10),
                intVal(pool, "min-idle", 2));
    }

    public static AppConfig get() {
        return INSTANCE;
    }

    public String getTokenSecret() {
        return tokenSecret;
    }

    public String getAuthHeader() {
        return authHeader;
    }

    public String getBearerPrefix() {
        return bearerPrefix;
    }

    public DbSettings getDb() {
        return db;
    }

    private static Map<String, Object> load() {
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream(CONFIG_FILE)) {
            if (in == null) {
                throw new IllegalStateException(CONFIG_FILE + " not found on the classpath");
            }
            Map<String, Object> root = new Yaml().load(in);
            return root == null ? Map.of() : root;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load " + CONFIG_FILE, e);
        }
    }

    private static Map<String, Object> section(Map<String, Object> root, String key) {
        Object value = root.get(key);
        if (!(value instanceof Map)) {
            throw new IllegalStateException("Missing or invalid '" + key + "' section in " + CONFIG_FILE);
        }
        return (Map<String, Object>) value;
    }

    private static Map<String, Object> optSection(Map<String, Object> root, String key) {
        Object value = root.get(key);
        return value instanceof Map ? (Map<String, Object>) value : Map.of();
    }

    private static int intVal(Map<String, Object> map, String key, int defaultValue) {
        String raw = resolve(str(map, key));
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            LOG.warn("Invalid integer for '{}' ({}); using default {}", key, raw, defaultValue);
            return defaultValue;
        }
    }

    private static String str(Map<String, Object> map, String key) {
        return str(map, key, null);
    }

    private static String str(Map<String, Object> map, String key, String defaultValue) {
        Object value = map.get(key);
        return value == null ? defaultValue : value.toString();
    }

    /** Replaces ${VAR} / ${VAR:default} with env var, then system property, then the inline default. */
    private static String resolve(String value) {
        if (value == null) {
            return null;
        }
        Matcher m = PLACEHOLDER.matcher(value);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String name = m.group(1).trim();
            String inlineDefault = m.group(2);
            String resolved = System.getenv(name);
            if (resolved == null) {
                resolved = System.getProperty(name);
            }
            if (resolved == null) {
                resolved = inlineDefault == null ? "" : inlineDefault;
            }
            m.appendReplacement(out, Matcher.quoteReplacement(resolved));
        }
        m.appendTail(out);
        return out.toString();
    }
}
