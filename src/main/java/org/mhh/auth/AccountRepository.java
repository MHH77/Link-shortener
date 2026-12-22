package org.mhh.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
@RequiredArgsConstructor
class AccountRepository {
    private final JdbcTemplate db;
    private static final RowMapper<Account> MAP = (row, index) -> new Account(
            row.getObject("id", UUID.class), row.getString("email"), row.getString("display_name"),
            Account.Role.valueOf(row.getString("authority")), Account.Status.valueOf(row.getString("status")),
            row.getObject("created_at", java.time.OffsetDateTime.class).toInstant(),
            row.getObject("updated_at", java.time.OffsetDateTime.class).toInstant(),
            row.getTimestamp("last_login") == null ? null : row.getTimestamp("last_login").toInstant());

    Account get(UUID id, boolean lock) {
        return db.query("select * from account where id=?" + (lock ? " for update" : ""), MAP, id)
                .stream().findFirst().orElseThrow(() -> new ApiFailure(404, "USER_NOT_FOUND"));
    }

    List<Account> list(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new ApiFailure(400, "VALIDATION_FAILED");
        return db.query("select * from account order by created_at,id limit ? offset ?", MAP, size, (long) page * size);
    }

    void revokeAll(UUID id) {
        db.update("update login_session set revoked=true where account_id=? and not revoked", id);
    }

    int admins() {
        db.queryForObject("select id from admin_guard where id=1 for update", Integer.class);
        return db.queryForObject("select count(*) from account where authority='ADMIN' and status='ACTIVE'", Integer.class);
    }
}
