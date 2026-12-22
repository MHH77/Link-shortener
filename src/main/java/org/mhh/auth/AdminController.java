package org.mhh.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
class AdminController {
    private final AccountRepository accounts;
    private final AccountService service;
    record ChangeRole(@NotNull Account.Role role) {}
    record ChangeStatus(@NotNull Account.Status status) {}

    @GetMapping
    public List<Account> list(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="25") int size) {
        return accounts.list(page, size);
    }

    @GetMapping("/{id}")
    public Account user(@PathVariable UUID id) { return accounts.get(id, false); }

    @PatchMapping("/{id}/roles")
    public Account role(Authentication actor, @PathVariable UUID id, @Valid @RequestBody ChangeRole body) {
        return service.administer(UUID.fromString(actor.getName()), id, body.role(), null);
    }

    @PatchMapping("/{id}/status")
    public Account status(Authentication actor, @PathVariable UUID id, @Valid @RequestBody ChangeStatus body) {
        return service.administer(UUID.fromString(actor.getName()), id, null, body.status());
    }
}
