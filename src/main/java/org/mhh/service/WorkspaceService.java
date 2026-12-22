package org.mhh.service;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.mhh.domain.OwnerWorkspace;
import org.mhh.dto.CreateUrlRequest;
import org.mhh.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional
public class WorkspaceService {
    private final WorkspaceRepository workspaces;
    private final UrlRepository links;
    private final UrlService urls;
    private final LinkAnalytics analytics;
    private final SecureRandom random = new SecureRandom();

    public record Credential(String workspaceKey) {}
    public record AnalyticsCredential(String analyticsKey) {}
    public record AnalyticsAccess(boolean enabled) {}
    private static final String ANALYTICS_PREFIX = "read_";

    @Transactional(readOnly = true)
    public AnalyticsAccess analyticsAccess(String key) {
        return new AnalyticsAccess(authenticate(key, false).getAnalyticsKeyHash() != null);
    }

    public AnalyticsCredential issueAnalyticsKey(String key) {
        OwnerWorkspace workspace = authenticate(key, true);
        return issueAnalyticsKey(workspace);
    }

    AnalyticsCredential issueAnalyticsKey(OwnerWorkspace workspace) {
        String replacement = ANALYTICS_PREFIX + newKey();
        workspace.rotateAnalyticsKey(hash(replacement));
        return new AnalyticsCredential(replacement);
    }

    public void revokeAnalyticsKey(String key) {
        authenticate(key, true).revokeAnalyticsKey();
    }

    public Credential create() {
        String key = newKey();
        workspaces.save(new OwnerWorkspace(hash(key)));
        return new Credential(key);
    }

    public Credential rotate(String key) {
        return rotate(authenticate(key, true));
    }

    Credential rotate(OwnerWorkspace workspace) {
        String replacement = newKey();
        workspace.rotate(hash(replacement));
        return new Credential(replacement);
    }

    public void delete(String key) {
        workspaces.delete(authenticate(key, true));
    }

    public UrlService.CreatedLink createLink(String key, CreateUrlRequest request) {
        return createLink(authenticate(key, true), request);
    }

    UrlService.CreatedLink createLink(OwnerWorkspace workspace, CreateUrlRequest request) {
        UrlService.CreatedLink created = urls.createUrl(request);
        created.url().setWorkspaceId(workspace.getId());
        return created;
    }

    public void attach(String key, String code, String token) {
        var workspace = authenticate(key, true);
        var link = urls.lockOwnedLink(code, token);
        if (link.getWorkspaceId() != null && !workspace.getId().equals(link.getWorkspaceId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Detach the link from its current workspace first.");
        }
        link.setWorkspaceId(workspace.getId());
    }

    public void detach(String key, String code, String token) {
        var workspace = authenticate(key, true);
        var link = urls.lockOwnedLink(code, token);
        if (workspace.getId().equals(link.getWorkspaceId())) {
            link.setWorkspaceId(null);
        }
    }

    @Transactional(readOnly = true)
    public List<UrlRepository.WorkspaceLink> list(String key, long beforeId) {
        return list(authenticate(key, false), beforeId);
    }

    List<UrlRepository.WorkspaceLink> list(OwnerWorkspace workspace, long beforeId) {
        if (beforeId <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "beforeId must be positive");
        return links.findByWorkspaceIdAndIdLessThanOrderByIdDesc(workspace.getId(), beforeId, PageRequest.of(0, 50));
    }

    @Transactional(readOnly = true)
    public LinkAnalytics.Report report(String key, LocalDate from, LocalDate to) {
        return analytics.workspaceReport(analyticsWorkspaceId(key), from, to);
    }

    @Transactional(readOnly = true)
    public List<LinkAnalytics.RankedLink> topLinks(String key, LocalDate from, LocalDate to, int limit) {
        return analytics.topLinks(analyticsWorkspaceId(key), from, to, limit);
    }

    private long analyticsWorkspaceId(String key) {
        if (key != null && key.startsWith(ANALYTICS_PREFIX) && key.length() == ANALYTICS_PREFIX.length() + 43) {
            return workspaces.findByAnalyticsKeyHash(hash(key)).orElseThrow(WorkspaceService::forbidden).getId();
        }
        return authenticate(key, false).getId();
    }

    OwnerWorkspace authenticate(String key, boolean lock) {
        if (key == null || key.length() != 43) throw forbidden();
        String digest = hash(key);
        return (lock ? workspaces.lockByKeyHash(digest) : workspaces.findByKeyHash(digest))
                .orElseThrow(WorkspaceService::forbidden);
    }

    private static org.mhh.auth.ApiFailure forbidden() {
        return new org.mhh.auth.ApiFailure(403, "INVALID_WORKSPACE_CREDENTIALS");
    }

    private String newKey() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
