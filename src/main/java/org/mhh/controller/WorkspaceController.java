package org.mhh.controller;

import java.util.List;
import java.time.LocalDate;
import org.mhh.service.LinkAnalytics;
import lombok.RequiredArgsConstructor;
import org.mhh.repository.UrlRepository.WorkspaceLink;
import org.mhh.service.WorkspaceService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/workspaces")
@RequiredArgsConstructor
public class WorkspaceController {
    private final WorkspaceService service;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceService.Credential create() {
        return service.create();
    }

    @PostMapping("/me/key")
    public WorkspaceService.Credential rotate(@RequestHeader(value = "X-Workspace-Key", required = false) String key) {
        return service.rotate(key);
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestHeader(value = "X-Workspace-Key", required = false) String key) {
        service.delete(key);
    }

    @PutMapping("/me/links/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void attach(@RequestHeader(value = "X-Workspace-Key", required = false) String key,
                       @RequestHeader(value = "X-Management-Token", required = false) String token,
                       @PathVariable String code) {
        service.attach(key, code, token);
    }

    @DeleteMapping("/me/links/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void detach(@RequestHeader(value = "X-Workspace-Key", required = false) String key,
                       @RequestHeader(value = "X-Management-Token", required = false) String token,
                       @PathVariable String code) {
        service.detach(key, code, token);
    }

    @GetMapping("/me/analytics-key")
    public WorkspaceService.AnalyticsAccess analyticsAccess(
            @RequestHeader(value = "X-Workspace-Key", required = false) String key) {
        return service.analyticsAccess(key);
    }

    @PostMapping("/me/analytics-key")
    public WorkspaceService.AnalyticsCredential issueAnalyticsKey(
            @RequestHeader(value = "X-Workspace-Key", required = false) String key) {
        return service.issueAnalyticsKey(key);
    }

    @DeleteMapping("/me/analytics-key")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeAnalyticsKey(@RequestHeader(value = "X-Workspace-Key", required = false) String key) {
        service.revokeAnalyticsKey(key);
    }

    @GetMapping("/me/analytics/top-links")
    public List<LinkAnalytics.RankedLink> topLinks(
            @RequestHeader(value = "X-Workspace-Key", required = false) String key,
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(defaultValue = "10") int limit) {
        return service.topLinks(key, from, to, limit);
    }

    @GetMapping("/me/analytics/report")
    public LinkAnalytics.Report report(@RequestHeader(value = "X-Workspace-Key", required = false) String key,
                                       @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.report(key, from, to);
    }

    @GetMapping("/me/links")
    public List<WorkspaceLink> list(@RequestHeader(value = "X-Workspace-Key", required = false) String key,
                                    @RequestParam(defaultValue = "9223372036854775807") long beforeId) {
        return service.list(key, beforeId);
    }
}
