package org.mhh.auth;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
class AuthController {
    private final AccountService accounts;
    private final SessionService sessions;
    private final Tokens tokens;

    record Registration(@NotBlank @Email @Size(max=254) String email, @NotBlank @Size(max=72) String password,
                        @NotBlank @Size(max=80) String displayName) {}
    record Login(@NotBlank @Email @Size(max=254) String email, @NotBlank @Size(max=72) String password) {}

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Account register(@Valid @RequestBody Registration body) { return accounts.register(body); }

    @PostMapping("/login")
    Tokens.Access login(@Valid @RequestBody Login body, HttpServletResponse response) {
        return deliver(sessions.login(body.email(), body.password()), response);
    }

    @PostMapping("/refresh")
    Tokens.Access refresh(@CookieValue(name="refresh", defaultValue="") String cookie, HttpServletResponse response) {
        return deliver(sessions.refresh(cookie), response);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@CookieValue(name="refresh", defaultValue="") String cookie, HttpServletResponse response) {
        sessions.logout(cookie);
        setCookie(response, "", 0);
    }

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logoutAll(Authentication user, HttpServletResponse response) {
        sessions.logoutAll(UUID.fromString(user.getName()));
        setCookie(response, "", 0);
    }

    private Tokens.Access deliver(SessionService.Issued issued, HttpServletResponse response) {
        setCookie(response, issued.cookie(), issued.seconds());
        return issued.access();
    }

    private void setCookie(HttpServletResponse response, String value, long seconds) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("refresh", value)
                .httpOnly(true).secure(tokens.secure).sameSite("Strict").path("/api/v1/auth").maxAge(seconds).build().toString());
    }
}
