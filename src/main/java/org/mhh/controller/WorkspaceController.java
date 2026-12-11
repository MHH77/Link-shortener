package org.mhh.controller;

import java.util.List;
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

    @GetMapping("/me/links")
    public List<WorkspaceLink> list(@RequestHeader(value = "X-Workspace-Key", required = false) String key,
                                    @RequestParam(defaultValue = "9223372036854775807") long beforeId) {
        return service.list(key, beforeId);
    }
}
