package org.mhh.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
class ProfileController {
    private final AccountService service;
    private final AccountRepository accounts;
    record Rename(@NotBlank @Size(max=80) String displayName) {}
    record Password(@NotBlank @Size(max=72) String currentPassword, @NotBlank @Size(max=72) String newPassword) {}

    @GetMapping
    Account me(Authentication user) { return accounts.get(UUID.fromString(user.getName()), false); }

    @PatchMapping
    Account rename(Authentication user, @Valid @RequestBody Rename body) {
        return service.rename(UUID.fromString(user.getName()), body.displayName());
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void change(Authentication user, @Valid @RequestBody Password body) {
        service.changePassword(UUID.fromString(user.getName()), body.currentPassword(), body.newPassword());
    }
}
