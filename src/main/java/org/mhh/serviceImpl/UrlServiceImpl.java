package org.mhh.serviceImpl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mhh.dto.CreateUrlRequest;
import org.mhh.dto.UpdateUrlRequest;
import org.mhh.exception.DuplicateUrlException;
import org.mhh.exception.LinkExpiredException;
import org.mhh.exception.UrlNotFoundException;
import org.mhh.service.UrlService;
import org.mhh.service.ClickTrackingService;
import org.mhh.domain.Url;
import org.mhh.auth.ApiFailure;
import org.mhh.service.Visitor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.mhh.repository.UrlRepository;
import org.mhh.util.Base62Encoder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class UrlServiceImpl implements UrlService {

    private final org.springframework.security.crypto.password.PasswordEncoder passwords;
    private final org.mhh.service.DestinationHealth health;
    private final UrlRepository urlRepository;
    private final ClickTrackingService clickTrackingService;
    private final org.mhh.service.RedirectCache redirectCache;

    @Value("${url-shortener.id-offset}")
    private long idOffset;

    @Value("${app.legacy-token-edits:false}")
    private boolean legacyTokenEdits;

    @Value("${app.base-url}")
    private URI publicOrigin;

    @Override
    @Transactional
    public CreatedLink createUrl(CreateUrlRequest request) {
        if (request.usesPremium()) throw new ApiFailure(403, "REGISTRATION_REQUIRED_FOR_PREMIUM_FEATURE");
        return create(request, null);
    }

    private UUID owner() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public CreatedLink createPersonal(CreateUrlRequest request) {
        return create(request, owner());
    }

    private CreatedLink create(CreateUrlRequest request, UUID account) {
        validateDestination(request.getOriginalUrl());
        if (account == null && urlRepository.findByOwnerIdIsNullAndOriginalUrl(request.getOriginalUrl()).isPresent()) {
            throw new DuplicateUrlException("That destination or alias is already in use.");
        }

        Url newUrl = new Url();
        String token = UUID.randomUUID().toString();
        if (account == null) newUrl.setManagementTokenHash(hashToken(token));
        else {
            token = null;
            newUrl.setOwnerId(account);
            configure(newUrl, request);
        }
        if (request.getAlias() != null) {
            newUrl.setShortCode("@" + request.getAlias());
        }
        newUrl.setOriginalUrl(request.getOriginalUrl());

        newUrl.setClickCount(0);

        try {
            if (newUrl.getShortCode() != null) urlRepository.reserveAlias(newUrl.getShortCode());
            Url savedUrl = urlRepository.saveAndFlush(newUrl);
            if (savedUrl.getShortCode() == null) {
                savedUrl.setShortCode(Base62Encoder.encode(Math.addExact(savedUrl.getId(), idOffset)));
            }
            if (account == null) redirectCache.rememberAfterCommit(savedUrl.getShortCode(), savedUrl.getId(), savedUrl.getOriginalUrl());
            log.info("event=link_created linkId={} customAlias={}", savedUrl.getId(), request.getAlias() != null);
            return new CreatedLink(savedUrl, token);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateOrOriginal(ex);
        }
    }

    private void configure(Url url, CreateUrlRequest request) {
        var expiry = request.getExpiresAt() == null ? request.getExpirationDate() : request.getExpiresAt();
        if (request.getExpirationDate() != null && request.getExpiresAt() != null
                || expiry != null && (!expiry.isAfter(ZonedDateTime.now())
                    || request.getActiveFrom() != null && !expiry.toInstant().isAfter(request.getActiveFrom()))
                || request.getMaxClicks() != null && request.getMaxClicks() < 1)
            throw new ApiFailure(400, "INVALID_LINK_LIMIT");
        url.setExpirationDate(expiry);
        url.setActiveFrom(request.getActiveFrom());
        url.setMaxClicks(request.getMaxClicks());
        url.setIosUrl(optionalTarget(request.getIosUrl()));
        url.setAndroidUrl(optionalTarget(request.getAndroidUrl()));
        url.setDesktopUrl(optionalTarget(request.getDesktopUrl()));
        url.setFallbackUrl(optionalTarget(request.getFallbackUrl()));
        url.setPasswordHash(encodeLinkPassword(request.getPassword()));
    }

    private String encodeLinkPassword(String password) {
        if (password == null) return null;
        if (password.isBlank() || password.length() < 4 || password.length() > 72
                || password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ApiFailure(400, "INVALID_LINK_PASSWORD");
        return passwords.encode(password);
    }

    private String optionalTarget(String value) {
        if (value != null) validateDestination(value);
        return value;
    }

    private static RuntimeException duplicateOrOriginal(DataIntegrityViolationException ex) {
        if (ex.getMostSpecificCause() instanceof java.sql.SQLException sql
                && "23505".equals(sql.getSQLState())) {
            return new DuplicateUrlException("That destination or alias is already in use.");
        }
        return ex;
    }

    private void validateDestination(String value) {
        try {
            if (value.length() > 2048) throw new ApiFailure(400, "URL_TOO_LONG");
            URI uri = URI.create(value);
            if (("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getRawUserInfo() == null && uri.getPort() != 0 && uri.getPort() <= 65535
                    && !value.matches("(?i).*%(0a|0d|00).*")) {
                if (uri.getScheme().equalsIgnoreCase(publicOrigin.getScheme())
                        && hostName(uri).equalsIgnoreCase(hostName(publicOrigin))
                        && effectivePort(uri) == effectivePort(publicOrigin)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Choose a destination outside the shortener's public origin.");
                }
                return;
            }
        } catch (IllegalArgumentException ignored) {
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use an absolute HTTP or HTTPS URL without credentials.");
    }

    private static String hostName(URI uri) {
        String host = uri.getHost();
        return host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() != -1) return uri.getPort();
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static String hashToken(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
    @Override
    public Url findByShortCode(String shortCode) {
        return urlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new UrlNotFoundException("Short code not found: " + shortCode));
    }

    @Override
    @Transactional
    public String getOriginalUrlAndTrackClick(String shortCode) {
        return resolve(shortCode, null, null, true);
    }

    @Override
    @Transactional
    public String previewDestination(String shortCode) {
        return resolve(shortCode, null, null, false);
    }

    @Override
    @Transactional
    public String resolve(String code, String agent, String password, boolean count) {
        var cached = count && password == null ? redirectCache.lookup(code) : null;
        if (cached != null) {
            if (clickTrackingService.trackIfCurrent(code, cached)) return cached.destination();
            redirectCache.invalidate(code);
        }
        Url url = count ? lockedLink(code) : findByShortCode(code);
        if (!url.isEnabled() || url.getModerationState() == org.mhh.domain.ModerationState.DISABLED)
            throw new ResponseStatusException(HttpStatus.GONE, "Link disabled");
        if (url.getMaxClicks() != null && url.getClickCount() >= url.getMaxClicks())
            throw new ApiFailure(410, "LINK_BURNED");
        if (url.getActiveFrom() != null && url.getActiveFrom().isAfter(java.time.Instant.now()))
            throw new ApiFailure(423, "LINK_SCHEDULED");
        if (url.getPasswordHash() != null) {
            if (password == null) throw new ApiFailure(403, "PASSWORD_REQUIRED");
            if (password.getBytes(StandardCharsets.UTF_8).length > 72 || !passwords.matches(password, url.getPasswordHash()))
                throw new ApiFailure(403, "INVALID_LINK_PASSWORD");
        } else if (password != null) throw new ApiFailure(400, "PASSWORD_NOT_REQUIRED");
        else if (!count && url.getMaxClicks() != null) throw new ApiFailure(403, "VISIT_REQUIRED");

        Visitor visitor = Visitor.parse(agent);
        String target = switch (visitor.os()) {
            case "Android" -> url.getAndroidUrl();
            case "iOS" -> url.getIosUrl();
            default -> visitor.device().equals("Desktop") ? url.getDesktopUrl() : null;
        };
        if (target == null) target = url.getOriginalUrl();
        boolean expired = url.getExpirationDate() != null && !url.getExpirationDate().isAfter(ZonedDateTime.now());
        if (expired && url.getFallbackUrl() == null) throw new LinkExpiredException("This link has expired");
        if (url.getFallbackUrl() != null && (expired || health.unavailable(target))) target = url.getFallbackUrl();
        if (count) {
            clickTrackingService.trackClick(url.getId());
            if (url.getOwnerId() == null && url.getMaxClicks() == null)
                redirectCache.remember(code, new org.mhh.service.RedirectCache.Target(url.getId(), target));
        }
        return target;
    }

    private Url lockedLink(String shortCode) {
        return urlRepository.lockByShortCode(shortCode)
                .orElseThrow(() -> new UrlNotFoundException("Short code not found: " + shortCode));
    }

    @Override
    @Transactional
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public Url editPersonal(String code, org.mhh.dto.LinkPatch patch) {
        Url url = urlRepository.findForUpdateByOwnerIdAndShortCode(owner(), code)
                .orElseThrow(() -> new ApiFailure(404, "LINK_NOT_FOUND"));
        boolean fallback = requested(patch.fallbackUrl(), patch.clearFallback());
        boolean ios = requested(patch.iosUrl(), patch.clearIos());
        boolean android = requested(patch.androidUrl(), patch.clearAndroid());
        boolean desktop = requested(patch.desktopUrl(), patch.clearDesktop());
        boolean password = requested(patch.password(), patch.clearPassword());
        boolean start = requested(patch.activeFrom(), patch.clearActiveFrom());
        boolean end = requested(patch.expiresAt(), patch.clearExpiration());
        if (patch.originalUrl() == null && patch.enabled() == null
                && !fallback && !ios && !android && !desktop && !password && !start && !end)
            throw new ApiFailure(400, "INVALID_PATCH");
        if (start || end) reschedule(url, patch, start, end);
        if (patch.originalUrl() != null) url.setOriginalUrl(optionalTarget(patch.originalUrl()));
        if (fallback) url.setFallbackUrl(optionalTarget(patch.fallbackUrl()));
        if (ios) url.setIosUrl(optionalTarget(patch.iosUrl()));
        if (android) url.setAndroidUrl(optionalTarget(patch.androidUrl()));
        if (desktop) url.setDesktopUrl(optionalTarget(patch.desktopUrl()));
        if (patch.enabled() != null) url.setEnabled(patch.enabled());
        if (password) url.setPasswordHash(encodeLinkPassword(patch.password()));
        return url;
    }

    private static void reschedule(Url url, org.mhh.dto.LinkPatch patch, boolean start, boolean end) {
        Instant launch = start ? timestamp(patch.activeFrom()) : url.getActiveFrom();
        ZonedDateTime expiry = url.getExpirationDate();
        if (end) {
            Instant instant = timestamp(patch.expiresAt());
            if (instant != null && !instant.isAfter(Instant.now()))
                throw new ApiFailure(400, "INVALID_LINK_LIMIT");
            expiry = instant == null ? null : instant.atZone(ZoneOffset.UTC);
        }
        if (launch != null && expiry != null && !expiry.toInstant().isAfter(launch))
            throw new ApiFailure(400, "INVALID_LINK_LIMIT");
        url.setActiveFrom(launch);
        url.setExpirationDate(expiry);
    }

    private static Instant timestamp(String value) {
        if (value == null) return null;
        try {
            var parsed = OffsetDateTime.parse(value);
            if (parsed.getYear() < 1 || parsed.getYear() > 9999 || parsed.getNano() % 1000 != 0)
                throw new ApiFailure(400, "VALIDATION_FAILED");
            return parsed.toInstant();
        } catch (java.time.format.DateTimeParseException invalid) {
            throw new ApiFailure(400, "VALIDATION_FAILED");
        }
    }

    private static boolean requested(Object value, Boolean clear) {
        if (!Boolean.TRUE.equals(clear)) return value != null;
        if (value != null) throw new ApiFailure(400, "INVALID_PATCH");
        return true;
    }

    @Override
    @Transactional
    public Url updateByShortCode(String shortCode, String token, UpdateUrlRequest request) {
        Url url = lockedLink(shortCode);
        requireOwner(url, token);
        if (!legacyTokenEdits) throw new ApiFailure(403, "REGISTRATION_REQUIRED_FOR_PREMIUM_FEATURE");
        return updateLocked(url, request);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Url updateLocked(Url url, UpdateUrlRequest request) {
        String destination = request.getOriginalUrl();
        boolean changesExpiration = request.getExpirationDate() != null || request.isClearExpiration();
        if (destination == null && !changesExpiration) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a new destination or an expiration change.");
        }
        if (request.getExpirationDate() != null && request.isClearExpiration()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set an expiration date or clear it, not both.");
        }
        if (destination != null && !destination.equals(url.getOriginalUrl())) {
            validateDestination(destination);
            if (urlRepository.findByOwnerIdIsNullAndOriginalUrl(destination).isPresent()) {
                throw new DuplicateUrlException("That destination or alias is already in use.");
            }
            url.setOriginalUrl(destination);
        }
        if (changesExpiration) {
            url.setExpirationDate(request.getExpirationDate());
        }
        try {
            Url savedUrl = urlRepository.saveAndFlush(url);
            redirectCache.invalidate(url.getShortCode());
            log.info("event=link_updated linkId={}", savedUrl.getId());
            return savedUrl;
        } catch (DataIntegrityViolationException ex) {
            throw duplicateOrOriginal(ex);
        }
    }

    @Override
    @Transactional
    public void deleteByShortCode(String shortCode, String token) {
        Url url = lockedLink(shortCode);
        requireOwner(url, token);
        deleteLocked(url);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void deleteLocked(Url url) {
        urlRepository.delete(url);
        redirectCache.invalidate(url.getShortCode());
        log.info("event=link_deleted linkId={}", url.getId());
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Url lockOwnedLink(String shortCode, String token) {
        Url link = lockedLink(shortCode);
        requireOwner(link, token);
        return link;
    }

    private static void requireOwner(Url url, String token) {
        if (token == null || url.getManagementTokenHash() == null || !MessageDigest.isEqual(
                hashToken(token).getBytes(StandardCharsets.US_ASCII),
                url.getManagementTokenHash().getBytes(StandardCharsets.US_ASCII))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A valid management token is required.");
        }
    }

    @Override
    @Transactional
    public String rotateToken(String shortCode, String token) {
        Url url = lockedLink(shortCode);
        requireOwner(url, token);
        return rotateLocked(url);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public String rotateLocked(Url url) {
        String replacement = UUID.randomUUID().toString();
        url.setManagementTokenHash(hashToken(replacement));
        log.info("event=management_token_rotated linkId={}", url.getId());
        return replacement;
    }

    @Override
    public Url findOwnedLink(String shortCode, String token) {
        Url link = findByShortCode(shortCode);
        requireOwner(link, token);
        return link;
    }
}
