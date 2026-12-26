package org.mhh.controller;

import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import java.time.LocalDate;
import java.util.List;
import org.mhh.service.Dashboard;
import org.mhh.service.LinkAnalytics;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class DashboardController {
    private final Dashboard dashboard;

    @GetMapping("/dashboard/summary")
    public Dashboard.Summary summary() { return dashboard.summary(); }

    @Operation(summary="Daily clicks across current personal links", description="Inclusive ISO dates within the last 30 UTC days. Returns all days, including zeroes, oldest first.")
    @GetMapping("/dashboard/analytics/report")
    public LinkAnalytics.Report daily(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return dashboard.daily(from, to);
    }

    @Operation(summary="Rank visited personal links", description="Inclusive dates in the last 30 UTC days; limit 1-50 (default 10). Clicks descending, then code ascending.")
    @GetMapping("/dashboard/analytics/top-links")
    public List<LinkAnalytics.RankedLink> ranking(@RequestParam LocalDate from, @RequestParam LocalDate to,
                                                   @RequestParam(defaultValue="10") int limit) {
        return dashboard.ranking(from, to, limit);
    }

    @GetMapping("/links")
    public Dashboard.Page list(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return dashboard.list(page,size);
    }

    @GetMapping("/links/{code}")
    public Dashboard.Detail detail(@PathVariable String code) { return dashboard.get(code); }

    @DeleteMapping("/links/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String code) { dashboard.delete(code); }

    @GetMapping("/links/{code}/analytics")
    public Dashboard.Report report(@PathVariable String code) { return dashboard.report(code); }

    @Operation(summary="Inspect personal link activity for a selected period", description="Exact daily click buckets and independently recorded visit estimates with up to 100 referrers. Inclusive dates in the last 30 UTC days.")
    @GetMapping("/links/{code}/analytics/report")
    public Dashboard.PeriodActivity activity(@PathVariable String code, @RequestParam LocalDate from,
                                             @RequestParam LocalDate to) {
        return dashboard.activity(code, from, to);
    }

    @GetMapping(value="/links/{code}/qr.png", produces="image/png")
    public byte[] png(@PathVariable String code) throws Exception {
        return org.mhh.service.LinkQr.png(dashboard.get(code).shortUrl());
    }

    @GetMapping(value="/links/{code}/qr.svg", produces="image/svg+xml")
    public String svg(@PathVariable String code) throws Exception {
        return org.mhh.service.LinkQr.svg(dashboard.get(code).shortUrl());
    }
}
