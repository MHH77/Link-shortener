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
import org.mhh.repository.UrlRepository;
import org.mhh.util.Base62Encoder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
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

    private final UrlRepository urlRepository;
    private final ClickTrackingService clickTrackingService;
    private final org.mhh.service.RedirectCache redirectCache;

    @Value("${url-shortener.id-offset}")
    private long idOffset;

    @Value("${app.base-url}")
    private URI publicOrigin;

    @Override
    @Transactional
    public CreatedLink createUrl(CreateUrlRequest request) {
        validateDestination(request.getOriginalUrl());
        Optional<Url> existingUrl = urlRepository.findByOriginalUrl(request.getOriginalUrl());

        if (existingUrl.isPresent()) {
            throw new DuplicateUrlException("That destination or alias is already in use.");
        }

        Url newUrl = new Url();
        String token = UUID.randomUUID().toString();
        newUrl.setManagementTokenHash(hashToken(token));
        if (request.getAlias() != null) {
            newUrl.setShortCode("@" + request.getAlias());
        }
        newUrl.setOriginalUrl(request.getOriginalUrl());
        newUrl.setExpirationDate(request.getExpirationDate());
        newUrl.setClickCount(0);

        try {
            if (newUrl.getShortCode() != null) urlRepository.reserveAlias(newUrl.getShortCode());
            Url savedUrl = urlRepository.saveAndFlush(newUrl);
            if (savedUrl.getShortCode() == null) {
                savedUrl.setShortCode(Base62Encoder.encode(Math.addExact(savedUrl.getId(), idOffset)));
            }
            redirectCache.rememberAfterCommit(savedUrl.getShortCode(), savedUrl.getId(), savedUrl.getOriginalUrl());
            log.info("event=link_created linkId={} customAlias={}", savedUrl.getId(), request.getAlias() != null);
            return new CreatedLink(savedUrl, token);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateOrOriginal(ex);
        }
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
        var cached = redirectCache.lookup(shortCode);
        if (cached != null) {
            if (clickTrackingService.trackIfCurrent(shortCode, cached)) return cached.destination();
            redirectCache.invalidate(shortCode);
        }
        Url url = lockedLink(shortCode);
        requireActive(url);
        clickTrackingService.trackClick(url.getId());
        redirectCache.remember(shortCode, new org.mhh.service.RedirectCache.Target(url.getId(), url.getOriginalUrl()));
        return url.getOriginalUrl();
    }

    @Override
    @Transactional(readOnly = true)
    public String previewDestination(String shortCode) {
        Url url = findByShortCode(shortCode);
        requireActive(url);
        return url.getOriginalUrl();
    }

    private Url lockedLink(String shortCode) {
        return urlRepository.lockByShortCode(shortCode)
                .orElseThrow(() -> new UrlNotFoundException("Short code not found: " + shortCode));
    }

    private void requireActive(Url url) {
        if (url.getModerationState() == org.mhh.domain.ModerationState.DISABLED) {
            throw new ResponseStatusException(HttpStatus.GONE, "Link disabled");
        }
        if (url.getExpirationDate() != null && url.getExpirationDate().isBefore(ZonedDateTime.now())) {
            log.debug("event=redirect_expired linkId={}", url.getId());
            throw new LinkExpiredException("This link has expired on " + url.getExpirationDate());
        }

    }

    @Override
    @Transactional
    public Url updateByShortCode(String shortCode, String token, UpdateUrlRequest request) {
        Url url = lockedLink(shortCode);
        requireOwner(url, token);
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
            if (urlRepository.findByOriginalUrl(destination).isPresent()) {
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
