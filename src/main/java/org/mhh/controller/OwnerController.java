package org.mhh.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mhh.service.OwnedWorkspaces;
import org.mhh.service.OwnedWorkspaces.Summary;
import org.mhh.service.WorkspaceService.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static org.springframework.http.HttpStatus.NO_CONTENT;

@RestController
@RequestMapping("/api/v1/workspaces")
@RequiredArgsConstructor
public class OwnerController {
    private final OwnedWorkspaces owned;

    @GetMapping
    public List<Summary> list(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="25") int size) {
        return owned.list(page,size);
    }

    @PostMapping("/claim")
    public Summary claim(@RequestHeader(value="X-Workspace-Key", required=false) String key) {
        return owned.claim(key);
    }

    @GetMapping("/{id}")
    public Summary get(@PathVariable long id) { return owned.get(id); }

    @PatchMapping("/{id}")
    public Summary rename(@PathVariable long id, @Valid @RequestBody WorkspaceController.Name body) {
        return owned.rename(id, body.name());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(NO_CONTENT)
    public void delete(@PathVariable long id) { owned.delete(id); }

    @GetMapping("/{id}/key")
    public AnalyticsAccess keyStatus(@PathVariable long id) { return new AnalyticsAccess(owned.get(id).keyEnabled()); }

    @PostMapping("/{id}/key")
    public Credential rotate(@PathVariable long id) { return owned.rotate(id); }

    @DeleteMapping("/{id}/key")
    @ResponseStatus(NO_CONTENT)
    public void revoke(@PathVariable long id) { owned.revoke(id); }

    @GetMapping("/{id}/analytics-key")
    public AnalyticsAccess status(@PathVariable long id) { return new AnalyticsAccess(owned.get(id).analyticsEnabled()); }

    @PostMapping("/{id}/analytics-key")
    public AnalyticsCredential issue(@PathVariable long id) { return owned.analyticsKey(id); }

    @DeleteMapping("/{id}/analytics-key")
    @ResponseStatus(NO_CONTENT)
    public void revokeAnalytics(@PathVariable long id) { owned.revokeAnalytics(id); }
}
