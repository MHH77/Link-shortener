package org.mhh.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Component
class Tokens {
    private final String issuer;
    private final String audience;
    private final int lifetime;
    final int refreshSeconds;
    final boolean secure;
    private final NimbusJwtDecoder decoder;
    private final JwtEncoder encoder;

    Tokens(@Value("${JWT_SECRET:}") String secret, @Value("${JWT_ISSUER:link-shortener}") String issuer,
           @Value("${JWT_AUDIENCE:link-api}") String audience, @Value("${JWT_SECONDS:600}") int lifetime,
           @Value("${REFRESH_SECONDS:1209600}") int refreshSeconds,
           @Value("${COOKIE_SECURE:false}") boolean secure, Environment env) {
        boolean prod = env.matchesProfiles("prod");
        if (prod && (secret.isBlank() || !secure) || issuer.isBlank() || audience.isBlank()
                || lifetime < 1 || lifetime > 1800 || refreshSeconds <= lifetime || refreshSeconds > 7776000)
            throw new IllegalArgumentException("Check JWT and cookie settings");
        byte[] bytes = secret.isEmpty() ? new SecureRandom().generateSeed(32) : Base64.getDecoder().decode(secret);
        if (bytes.length < 32) throw new IllegalArgumentException("JWT_SECRET requires at least 32 random bytes");
        var key = new SecretKeySpec(bytes, "HmacSHA256");
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new JwtIssuerValidator(issuer));
        this.issuer = issuer;
        this.audience = audience;
        this.lifetime = lifetime;
        this.refreshSeconds = refreshSeconds;
        this.secure = secure;
    }

    record Access(String accessToken, String tokenType, long expiresIn, Account user) {}

    Access issue(Account account, UUID session) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience))
                .subject(account.id().toString()).claim("sid", session.toString()).claim("role", account.role().name())
                .issuedAt(now).expiresAt(now.plusSeconds(lifetime)).id(UUID.randomUUID().toString()).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Access(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), "Bearer", lifetime, account);
    }

    @Bean
    JwtDecoder jwtDecoder(JdbcTemplate db) {
        return raw -> {
            Jwt jwt = decoder.decode(raw);
            Instant now = Instant.now();
            if (jwt.getAudience() == null || !jwt.getAudience().contains(audience) || jwt.getExpiresAt() == null
                    || jwt.getIssuedAt() == null || jwt.getIssuedAt().isAfter(now)
                    || jwt.getExpiresAt().isAfter(jwt.getIssuedAt().plusSeconds(lifetime))
                    || jwt.getNotBefore() != null && jwt.getNotBefore().isAfter(now))
                throw new BadJwtException("INVALID_TOKEN");
            if (!jwt.getExpiresAt().isAfter(now)) throw new BadJwtException("ACCESS_TOKEN_EXPIRED");
            try {
                boolean valid = Boolean.TRUE.equals(db.queryForObject("""
                        select exists(select 1 from login_session s join account a on s.account_id=a.id
                        where s.id=? and a.id=? and a.status='ACTIVE' and a.authority=?
                        and not s.revoked and s.expires_at>current_timestamp)
                        """, Boolean.class, UUID.fromString(jwt.getClaimAsString("sid")),
                        UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("role")));
                if (!valid) throw new BadJwtException("INVALID_TOKEN");
            } catch (IllegalArgumentException | NullPointerException ex) {
                throw new BadJwtException("INVALID_TOKEN");
            }
            return jwt;
        };
    }
}
