package org.mhh.service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class ClickTelemetry {
    private final JdbcTemplate db;
    private final SecretKeySpec key;

    public ClickTelemetry(JdbcTemplate db, @Value("${TELEMETRY_SECRET:}") String secret) {
        this.db = db;
        byte[] salt = secret.isBlank() ? new java.security.SecureRandom().generateSeed(32)
                : java.util.Base64.getDecoder().decode(secret);
        if (salt.length < 32) throw new IllegalArgumentException("TELEMETRY_SECRET requires 32 random bytes");
        key = new SecretKeySpec(salt, "HmacSHA256");
    }

    @Async("telemetryExecutor")
    public void record(String code, String ip, String agent, String referer, Instant time) {
        var visitor = Visitor.parse(agent);
        byte[] id;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            id = mac.doFinal((code + "|" + ip + "|" + agent).getBytes(StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
        db.update("""
                insert into click_visit(link_id,visited_at,visitor_id,os,device,browser,referrer)
                select id,?,?,?,?,?,? from url where short_code=? and owner_id is not null
                """, time, id, visitor.os(), visitor.device(), visitor.browser(), host(referer), code);
    }

    private String host(String value) {
        if (value != null) {
            try {
                String host = URI.create(value).getHost();
                if (host != null && host.length() <= 255) return host.toLowerCase(Locale.ROOT);
            } catch (IllegalArgumentException ignored) {}
        }
        return "Direct";
    }

    @Scheduled(cron="0 10 3 * * *", zone="UTC")
    public void purge() {
        db.update("delete from click_visit where visited_at < dateadd(day,-90,current_timestamp)");
    }
}
