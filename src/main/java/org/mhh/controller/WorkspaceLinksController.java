package org.mhh.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mhh.dto.*;
import org.mhh.repository.UrlRepository.WorkspaceLink;
import org.mhh.service.LinkAnalytics.*;
import org.mhh.service.WorkspaceLinks;
import org.mhh.service.WorkspaceLinks.Detail;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/workspaces/{id}")
@RequiredArgsConstructor
public class WorkspaceLinksController {
    private final WorkspaceLinks links;

    @GetMapping("/links")
    public List<WorkspaceLink> list(@PathVariable long id, @RequestParam(defaultValue="9223372036854775807") long beforeId) {
        return links.list(id,beforeId);
    }

    @PostMapping("/links")
    public ResponseEntity<Detail> create(@PathVariable long id, @Valid @RequestBody CreateUrlRequest body) {
        var created = links.create(id,body);
        return ResponseEntity.status(201).header("X-Management-Token",created.managementToken()).body(Detail.of(created.url()));
    }

    @GetMapping("/links/{code}")
    public Detail detail(@PathVariable long id, @PathVariable String code) { return links.detail(id,code); }

    @PatchMapping("/links/{code}")
    public Detail update(@PathVariable long id, @PathVariable String code, @Valid @RequestBody UpdateUrlRequest body) {
        return links.update(id,code,body);
    }

    @DeleteMapping("/links/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id, @PathVariable String code) { links.delete(id,code); }

    @PostMapping("/links/{code}/management-token")
    public ResponseEntity<Void> rotate(@PathVariable long id, @PathVariable String code) {
        return ResponseEntity.noContent().header("X-Management-Token",links.rotate(id,code)).build();
    }

    @GetMapping("/links/{code}/analytics")
    public List<DailyClicks> recent(@PathVariable long id, @PathVariable String code) { return links.recent(id,code); }

    @GetMapping("/links/{code}/analytics/report")
    public Report linkReport(@PathVariable long id, @PathVariable String code,
                             @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return links.linkReport(id,code,from,to);
    }

    @GetMapping("/analytics/report")
    public Report report(@PathVariable long id, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return links.report(id,from,to);
    }

    @GetMapping("/analytics/top-links")
    public List<RankedLink> ranking(@PathVariable long id, @RequestParam LocalDate from, @RequestParam LocalDate to,
                                    @RequestParam(defaultValue="10") int limit) {
        return links.ranking(id,from,to,limit);
    }
}
