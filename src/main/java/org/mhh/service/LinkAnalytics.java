package org.mhh.service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LinkAnalytics {
    private final JdbcTemplate jdbc;

    public record DailyClicks(LocalDate day, long clicks) {}
    @io.swagger.v3.oas.annotations.media.Schema(name="DailyClickReport")
    public record Report(LocalDate from, LocalDate to, long totalClicks, List<DailyClicks> days) {}

    public Report report(long linkId, LocalDate from, LocalDate to) {
        return queryReport("select click_day, clicks from daily_click where link_id = ? and click_day between ? and ?",
                linkId, from, to);
    }

    public Report workspaceReport(long workspaceId, LocalDate from, LocalDate to) {
        return queryReport("""
                select d.click_day, sum(d.clicks)
                from url u join daily_click d on d.link_id = u.id
                where u.workspace_id = ? and d.click_day between ? and ?
                group by d.click_day
                """, workspaceId, from, to);
    }

    public Report personalReport(UUID ownerId, LocalDate from, LocalDate to) {
        return queryReport("""
                select d.click_day, sum(d.clicks)
                from url u join daily_click d on d.link_id = u.id
                where u.owner_id = ? and d.click_day between ? and ?
                group by d.click_day
                """, ownerId, from, to);
    }

    public record RankedLink(String shortCode, long clicks) {}

    public List<RankedLink> topLinks(long workspaceId, LocalDate from, LocalDate to, int limit) {
        return rank("u.workspace_id", workspaceId, from, to, limit);
    }

    public List<RankedLink> personalTopLinks(UUID ownerId, LocalDate from, LocalDate to, int limit) {
        return rank("u.owner_id", ownerId, from, to, limit);
    }

    // The scope column is a fixed identifier from one of the two callers, never request input.
    private List<RankedLink> rank(String scopeColumn, Object scopeId, LocalDate from, LocalDate to, int limit) {
        validateRange(from, to);
        if (limit < 1 || limit > 50) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "limit must be between 1 and 50.");
        }
        return jdbc.query("""
                select u.short_code, sum(d.clicks) as total
                from url u join daily_click d on d.link_id = u.id
                where %s = ? and d.click_day between ? and ?
                group by u.short_code
                order by total desc, u.short_code asc
                limit ?
                """.formatted(scopeColumn), (row, index) -> new RankedLink(row.getString(1), row.getLong(2)),
                scopeId, from, to, limit);
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (from.isAfter(to) || from.isBefore(today.minusDays(29)) || to.isAfter(today)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Choose an ordered range within the last 30 UTC calendar days.");
        }
    }

    private Report queryReport(String sql, Object scopeId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        var counts = new java.util.HashMap<LocalDate, Long>();
        jdbc.query(sql,
                (org.springframework.jdbc.core.RowCallbackHandler) row -> counts.put(
                        row.getObject(1, LocalDate.class), row.getLong(2)), scopeId, from, to);
        List<DailyClicks> days = from.datesUntil(to.plusDays(1))
                .map(day -> new DailyClicks(day, counts.getOrDefault(day, 0L))).toList();
        return new Report(from, to, days.stream().mapToLong(DailyClicks::clicks).sum(), days);
    }

    public List<DailyClicks> recent(long linkId) {
        return jdbc.query("select click_day, clicks from daily_click where link_id = ? and click_day >= ? order by click_day",
                (result, row) -> new DailyClicks(result.getObject(1, LocalDate.class), result.getLong(2)),
                linkId, cutoff());
    }

    @Scheduled(fixedDelayString = "PT1H")
    public void purge() {
        jdbc.update("delete from daily_click where click_day < ?", cutoff());
    }

    private LocalDate cutoff() {
        return LocalDate.now(ZoneOffset.UTC).minusDays(29);
    }
}
