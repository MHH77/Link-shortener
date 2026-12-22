package org.mhh.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.*;
import java.time.Instant;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

@Service
@RequiredArgsConstructor
@Transactional
class SessionService {
    private final AccountRepository accounts;
    private final JdbcTemplate db;
    private final Tokens tokens;
    private final AuthenticationManager authentication;
    private final SecureRandom random = new SecureRandom();

    record Issued(Tokens.Access access, String cookie, long seconds) {}
    private record Family(UUID id, UUID account, Instant expiry, boolean revoked, boolean consumed) {}

    Issued login(String email, String password) {
        UUID id;
        try {
            String normalized = AccountService.email(email);
            db.query("select id from account where email=? for update", (row,n) -> row.getString(1), normalized);
            var principal = authentication.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                    normalized, AccountService.password(password)));
            id = UUID.fromString(principal.getName());
            var account = accounts.get(id, true);
            if (account.status() != Account.Status.ACTIVE) throw new ApiFailure(401, "ACCOUNT_DISABLED");
        } catch (AuthenticationException ex) {
            throw new ApiFailure(401, "INVALID_CREDENTIALS");
        }
        db.update("update account set last_login=current_timestamp where id=?", id);
        var session = UUID.randomUUID();
        var expiry = Instant.now().plusSeconds(tokens.refreshSeconds);
        db.update("insert into login_session(id,account_id,expires_at) values(?,?,?)", session, id, expiry);
        return issue(accounts.get(id, false), session, tokens.refreshSeconds);
    }

    private Issued issue(Account user, UUID session, long seconds) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("insert into refresh_token(digest,session_id) values(?,?)", digest(raw), session);
        return new Issued(tokens.issue(user, session), raw, seconds);
    }

    private Family family(String raw) {
        return db.query("""
                select s.*, t.consumed from refresh_token t join login_session s on t.session_id=s.id
                where t.digest=?
                """, (row,n) -> new Family(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                row.getTimestamp("expires_at").toInstant(), row.getBoolean("revoked"), row.getBoolean("consumed")),
                digest(raw)).stream().findFirst().orElse(null);
    }

    @Transactional(noRollbackFor = ApiFailure.class)
    Issued refresh(String raw) {
        Family first = family(raw);
        if (first == null) throw new ApiFailure(401, "REFRESH_TOKEN_REVOKED");
        Account account = accounts.get(first.account(), true);
        Family current = family(raw);
        if (current == null || current.revoked() || account.status() != Account.Status.ACTIVE)
            throw new ApiFailure(401, "REFRESH_TOKEN_REVOKED");
        long seconds = current.expiry().getEpochSecond() - Instant.now().getEpochSecond();
        if (seconds <= 0) throw new ApiFailure(401, "REFRESH_TOKEN_EXPIRED");
        if (current.consumed()) {
            revoke(current.id());
            throw new ApiFailure(401, "REFRESH_TOKEN_REUSED");
        }
        db.update("update refresh_token set consumed=true where digest=?", digest(raw));
        return issue(account, current.id(), seconds);
    }

    void logout(String raw) {
        Family session = family(raw);
        if (session != null) {
            accounts.get(session.account(), true);
            revoke(session.id());
        }
    }

    void logoutAll(UUID id) {
        accounts.get(id, true);
        accounts.revokeAll(id);
    }

    private void revoke(UUID session) {
        db.update("update login_session set revoked=true where id=?", session);
    }

    private String digest(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
