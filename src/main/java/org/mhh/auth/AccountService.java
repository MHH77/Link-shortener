package org.mhh.auth;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.mhh.auth.Account.*;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional
class AccountService implements ApplicationRunner {
    private final JdbcTemplate db;
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final Environment env;
    private final Validator validator;

    static String email(String value) { return value.strip().toLowerCase(Locale.ROOT); }

    static String password(String value) {
        if (value.isBlank() || value.codePointCount(0, value.length()) < 12 || value.getBytes(UTF_8).length > 72
                || value.indexOf(0) >= 0) throw new ApiFailure(400, "VALIDATION_FAILED");
        return value;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = env.getProperty("INITIAL_ADMIN_EMAIL");
        String password = env.getProperty("INITIAL_ADMIN_PASSWORD");
        if (email == null && password == null) return;
        if (accounts.admins() != 0) return;
        var registration = new AuthController.Registration(email, password, "Administrator");
        if (!validator.validate(registration).isEmpty()) throw new IllegalStateException("Invalid bootstrap settings");
        log.info("Created administrator id={}", create(registration, Role.ADMIN).id());
    }

    Account register(AuthController.Registration request) { return create(request, Role.USER); }

    private Account create(AuthController.Registration request, Role role) {
        UUID id = UUID.randomUUID();
        try {
            db.update("insert into account(id,email,password_hash,display_name,authority,status) values(?,?,?,?,?,'ACTIVE')",
                    id, email(request.email()), encoder.encode(password(request.password())), request.displayName().strip(), role.name());
        } catch (DuplicateKeyException ex) {
            throw new ApiFailure(409, "EMAIL_ALREADY_EXISTS");
        }
        return accounts.get(id, false);
    }

    Account rename(UUID id, String name) {
        db.update("update account set display_name=?,updated_at=current_timestamp where id=?", name.strip(), id);
        return accounts.get(id, false);
    }

    void changePassword(UUID id, String current, String replacement) {
        accounts.get(id, true);
        if (!encoder.matches(password(current), db.queryForObject("select password_hash from account where id=?", String.class, id)))
            throw new ApiFailure(403, "INVALID_CREDENTIALS");
        db.update("update account set password_hash=?,updated_at=current_timestamp where id=?",
                encoder.encode(password(replacement)), id);
        accounts.revokeAll(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Account administer(UUID actor, UUID id, Role role, Status status) {
        int count = accounts.admins();
        Account admin = accounts.get(actor, true);
        if (admin.role() != Role.ADMIN || admin.status() != Status.ACTIVE) throw new ApiFailure(403,"ACCESS_DENIED");
        Account target = accounts.get(id, true);
        if (role == null) role = target.role();
        if (status == null) status = target.status();
        if (role == target.role() && status == target.status()) return target;
        if (count == 1 && target.role() == Role.ADMIN && target.status() == Status.ACTIVE)
            throw new ApiFailure(409, "LAST_ACTIVE_ADMIN");
        db.update("update account set authority=?,status=?,updated_at=current_timestamp where id=?", role.name(), status.name(), id);
        accounts.revokeAll(id);
        log.info("Account change actor={} target={} role={} status={}", actor, id, role, status);
        return accounts.get(id, false);
    }
}
