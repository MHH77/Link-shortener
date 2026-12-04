package org.mhh.config;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
public class ProductionSettings {
    public ProductionSettings(@Value("${app.base-url}") URI origin, @Value("${app.moderation-token}") String token,
                              @Value("${spring.datasource.url}") String database, @Value("${spring.datasource.password}") String password,
                              @Value("${app.cors-origin:}") String corsOrigin) {
        if (!corsOrigin.isEmpty()) {
            URI frontend = URI.create(corsOrigin);
            if (!"https".equalsIgnoreCase(frontend.getScheme()) || frontend.getHost() == null
                    || frontend.getRawUserInfo() != null || !frontend.getRawPath().isEmpty()
                    || frontend.getRawQuery() != null || frontend.getRawFragment() != null || frontend.getPort() > 65535) {
                throw new IllegalArgumentException("APP_CORS_ORIGIN must be an exact HTTPS origin");
            }
        }
        if (!"https".equalsIgnoreCase(origin.getScheme()) || origin.getHost() == null || origin.getUserInfo() != null
                || !origin.getPath().isEmpty() || origin.getQuery() != null || origin.getFragment() != null) {
            throw new IllegalArgumentException("APP_BASE_URL must be an HTTPS origin without a trailing slash");
        }
        if (token.isBlank() || token.length() < 32 || password.isBlank() || !database.startsWith("jdbc:h2:file:")) {
            throw new IllegalArgumentException("Configure file H2, a database password and a moderator secret of at least 32 characters");
        }
    }
}
