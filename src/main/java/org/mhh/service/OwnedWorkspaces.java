package org.mhh.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mhh.auth.ApiFailure;
import org.mhh.domain.OwnerWorkspace;
import org.mhh.repository.WorkspaceRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
@Transactional
@PreAuthorize("hasAnyRole('USER','ADMIN')")
@RequiredArgsConstructor
@Slf4j
public class OwnedWorkspaces {
    private final WorkspaceRepository workspaces;
    private final WorkspaceService credentials;

    public record Summary(long id, String name, boolean keyEnabled, boolean analyticsEnabled) {
        static Summary of(OwnerWorkspace workspace) {
            return new Summary(workspace.getId(), workspace.getName(), workspace.getKeyHash()!=null,
                    workspace.getAnalyticsKeyHash()!=null);
        }
    }

    private UUID owner() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    OwnerWorkspace require(long id) {
        return workspaces.findByIdAndOwnerId(id, owner())
                .orElseThrow(() -> new ApiFailure(404, "WORKSPACE_NOT_FOUND"));
    }

    public Summary create(String name) {
        var workspace = new OwnerWorkspace(null);
        workspace.claim(owner());
        workspace.rename(name);
        return Summary.of(workspaces.save(workspace));
    }

    public Summary claim(String key) {
        var workspace = credentials.authenticate(key, true);
        workspace.claim(owner());
        log.info("Workspace claim actor={} workspace={}", owner(), workspace.getId());
        return Summary.of(workspace);
    }

    @Transactional(readOnly=true)
    public List<Summary> list(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new ApiFailure(400,"VALIDATION_FAILED");
        return workspaces.findByOwnerIdOrderByIdDesc(owner(), PageRequest.of(page,size)).stream().map(Summary::of).toList();
    }

    public Summary get(long id) { return Summary.of(require(id)); }

    public Summary rename(long id, String name) {
        var workspace = require(id);
        workspace.rename(name);
        return Summary.of(workspace);
    }

    public void delete(long id) { workspaces.delete(require(id)); }

    public WorkspaceService.Credential rotate(long id) { return credentials.rotate(require(id)); }

    public void revoke(long id) { require(id).rotate(null); }

    public WorkspaceService.AnalyticsCredential analyticsKey(long id) {
        return credentials.issueAnalyticsKey(require(id));
    }

    public void revokeAnalytics(long id) { require(id).revokeAnalyticsKey(); }
}
