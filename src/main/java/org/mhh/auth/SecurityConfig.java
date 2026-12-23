package org.mhh.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.*;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import java.io.IOException;
import java.util.List;
import static org.springframework.security.config.Customizer.withDefaults;

@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
class SecurityConfig {
    private final ObjectMapper json;

    @Bean
    PasswordEncoder passwords() { return new BCryptPasswordEncoder(12); }

    @Bean
    AuthenticationManager authenticationManager(JdbcTemplate db, PasswordEncoder passwords) {
        var provider = new DaoAuthenticationProvider();
        provider.setPasswordEncoder(passwords);
        provider.setUserDetailsService(email -> db.query("select id,password_hash from account where email=?",
                (row, n) -> User.withUsername(row.getString("id")).password(row.getString("password_hash"))
                        .authorities("LOGIN").build(), email).stream().findFirst()
                .orElseThrow(() -> new UsernameNotFoundException("INVALID_CREDENTIALS")));
        return new ProviderManager(provider);
    }

    private void error(HttpServletRequest req, HttpServletResponse res, int status, String code) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        if (status == 401) res.setHeader("WWW-Authenticate", "Bearer");
        json.writeValue(res.getOutputStream(), new ApiFailure(status, code).body(req.getRequestURI()));
    }

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        AuthenticationEntryPoint unauthorized = (req, res, ex) -> error(req, res, 401,
                req.getHeader("Authorization") == null ? "UNAUTHORIZED" :
                        ex.getCause() != null && "ACCESS_TOKEN_EXPIRED".equals(ex.getCause().getMessage())
                                ? "ACCESS_TOKEN_EXPIRED" : "INVALID_TOKEN");
        var cookieRoutes = new AntPathRequestMatcher("/api/v1/auth/**", "POST");
        return http.cors(withDefaults())
                .csrf(csrf -> csrf.requireCsrfProtectionMatcher(request ->
                        cookieRoutes.matches(request) && !"1".equals(request.getHeader("X-CSRF-Guard"))))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout.disable())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler((req,res,ex) -> error(req,res,403,"ACCESS_DENIED")))
                .oauth2ResourceServer(resource -> resource.authenticationEntryPoint(unauthorized)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(token -> new JwtAuthenticationToken(token,
                                List.of(new SimpleGrantedAuthority("ROLE_" + token.getClaimAsString("role")))))))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/v1/features").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/links", "/api/v1/links/*/verify").permitAll()
                        .requestMatchers("/api/v1/links/**", "/api/v1/dashboard/**").hasAnyRole("USER","ADMIN")
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.POST,"/api/v1/workspaces").permitAll()
                        .requestMatchers("/api/v1/workspaces/me", "/api/v1/workspaces/me/**").permitAll()
                        .requestMatchers("/api/v1/workspaces", "/api/v1/workspaces/**").hasAnyRole("USER","ADMIN")
                        .requestMatchers("/api/v1/users/**", "/api/v1/auth/logout-all").hasAnyRole("USER","ADMIN")
                        .requestMatchers("/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/logout",
                                "/api/v1/auth/refresh", "/api/v1/urls/**",
                                "/api/v1/moderation/**", "/", "/*", "/site/**", "/swagger-ui/**",
                                "/v3/api-docs/**", "/actuator/health/**", "/actuator/metrics/**").permitAll()
                        .anyRequest().denyAll()).build();
    }
}
