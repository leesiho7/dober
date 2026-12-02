package com.example.demo.config;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fails startup with a readable message when a required secret/connection setting is missing.
 * Spring leaves an unresolved {@code ${DB_URL}} in place as literal text, which would otherwise surface
 * later as a confusing driver or crypto error.
 */
public class RequiredEnvironmentCheck implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    /** Spring property -> environment variable that is expected to provide it. */
    private static final Map<String, String> REQUIRED = new LinkedHashMap<>();

    static {
        REQUIRED.put("spring.datasource.url", "DB_URL");
        REQUIRED.put("spring.datasource.username", "DB_USERNAME");
        REQUIRED.put("spring.datasource.password", "DB_PASSWORD");
        REQUIRED.put("app.crypto.secret-key", "AES_SECRET_KEY");
    }

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        check(event.getEnvironment());
    }

    static void check(Environment environment) {
        List<String> missing = new ArrayList<>();
        REQUIRED.forEach((property, variable) -> {
            String value;
            try {
                value = environment.getProperty(property);
            } catch (IllegalArgumentException unresolvedPlaceholder) {
                // e.g. ${DB_URL} with no DB_URL defined
                value = null;
            }
            if (value == null || value.isBlank() || value.contains("${")) {
                missing.add(variable);
            }
        });
        if (!missing.isEmpty()) {
            throw new IllegalStateException(
                "Missing required environment variables: " + String.join(", ", missing)
                    + " (see .env.example)");
        }
    }
}
