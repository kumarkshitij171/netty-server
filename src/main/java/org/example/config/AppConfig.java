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

    /** Fallback secret used when TOKEN_SECRET is not provided. Must be >= 32 chars for HS256. */
    private static final String DEFAULT_TOKEN_SECRET = "very_strong_secret_change_me_in_production_32b";

    private static final AppConfig INSTANCE = new AppConfig();

    private final String tokenSecret;
    private final String authHeader;
    private final String bearerPrefix;

    private AppConfig() {
        Map<String, Object> auth = section(load(), "auth");
        this.authHeader = resolve(str(auth, "header", "Authorization"));
        this.bearerPrefix = resolve(str(auth, "bearer-prefix", "Bearer "));

        String secret = resolve(str(auth, "token-secret"));
        if (secret == null || secret.isBlank()) {
            LOG.warn("TOKEN_SECRET not set; using the built-in default secret. "
                    + "Set the TOKEN_SECRET env var (>= 32 chars) for production.");
            secret = DEFAULT_TOKEN_SECRET;
        }
        this.tokenSecret = secret;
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
