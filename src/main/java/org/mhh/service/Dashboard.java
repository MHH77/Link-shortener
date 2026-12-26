package org.mhh.service;

import lombok.RequiredArgsConstructor;
import org.mhh.auth.ApiFailure;
import org.mhh.domain.ModerationState;
import org.mhh.domain.Url;
import org.mhh.repository.UrlRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@PreAuthorize("hasAnyRole('USER','ADMIN')")
public class Dashboard {
    private final UrlRepository links;
    private final LinkAnalytics analytics;
    private final JdbcTemplate db;
    @Value("${app.base-url}") private String base;

    public record Detail(String shortCode, String shortUrl, String originalUrl, String status, long clickCount,
                         Instant activeFrom, Instant expiresAt, Long maxClicks, boolean passwordProtected,
                         String iosUrl, String androidUrl, String desktopUrl, String fallbackUrl, boolean enabled) {}
    public record Page(List<Detail> items, int page, int size, long totalElements, int totalPages) {}
    public record Summary(long totalLinks, long totalClicks, long activeLinks, long clicksToday) {}
    public record Report(long totalClicks, long uniqueClicks, Map<String,Long> os, Map<String,Long> devices,
                         Map<String,Long> browsers, Map<String,Long> referrers, List<LinkAnalytics.DailyClicks> days) {}
    public record ReferrerCount(String referrer, long visits) {}
    public record PeriodActivity(LinkAnalytics.Report clicks, long observedVisits, long estimatedUniqueVisitors,
                                 List<ReferrerCount> topReferrers) {}

    private UUID owner() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    private Url require(String code) {
        return links.findByOwnerIdAndShortCode(owner(), code).orElseThrow(() -> new ApiFailure(404,"LINK_NOT_FOUND"));
    }

    public Detail get(String code) { return detail(require(code)); }

    public Page list(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long)page * size > Integer.MAX_VALUE)
            throw new ApiFailure(400,"VALIDATION_FAILED");
        var results = links.findByOwnerIdOrderByIdDesc(owner(), PageRequest.of(page,size));
        return new Page(results.map(this::detail).getContent(), page, size, results.getTotalElements(), results.getTotalPages());
    }

    private Detail detail(Url link) {
        Instant now = Instant.now();
        var expiry = link.getExpirationDate() == null ? null : link.getExpirationDate().toInstant();
        String status = !link.isEnabled() || link.getModerationState() == ModerationState.DISABLED ? "DISABLED"
                : link.getMaxClicks() != null && link.getClickCount() >= link.getMaxClicks() ? "BURNED"
                : link.getActiveFrom() != null && link.getActiveFrom().isAfter(now) ? "SCHEDULED"
                : expiry != null && !expiry.isAfter(now) ? "EXPIRED" : "ACTIVE";
        return new Detail(link.getShortCode(), base + "/" + link.getShortCode(), link.getOriginalUrl(), status,
                link.getClickCount(), link.getActiveFrom(), expiry, link.getMaxClicks(), link.getPasswordHash()!=null,
                link.getIosUrl(), link.getAndroidUrl(), link.getDesktopUrl(), link.getFallbackUrl(), link.isEnabled());
    }

    @Transactional
    public void delete(String code) { links.delete(require(code)); }

    public Summary summary() {
        return db.queryForObject("""
                select count(*), coalesce(sum(click_count),0),
                count(case when enabled and (moderation_state is null or moderation_state <> 'DISABLED')
                  and (active_from is null or active_from <= current_timestamp)
                  and (expiration_date is null or expiration_date > current_timestamp)
                  and (max_clicks is null or max_clicks > click_count) then 1 end),
                coalesce(sum(d.clicks),0)
                from url u left join daily_click d on d.link_id=u.id and d.click_day=? where u.owner_id=?
                """, (row,index) -> new Summary(row.getLong(1),row.getLong(2),row.getLong(3),row.getLong(4)),
                java.time.LocalDate.now(java.time.ZoneOffset.UTC),owner());
    }

    public Report report(String code) {
        Url link = require(code);
        long id = link.getId();
        long unique = db.queryForObject("select count(distinct visitor_id) from click_visit where link_id=?", Long.class,id);
        return new Report(link.getClickCount(),unique,counts(id,"os"),counts(id,"device"),
                counts(id,"browser"),counts(id,"referrer"),analytics.recent(id));
    }

    public LinkAnalytics.Report daily(LocalDate from, LocalDate to) {
        return analytics.personalReport(owner(), from, to);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.SERIALIZABLE)
    public PeriodActivity activity(String code, LocalDate from, LocalDate to) {
        long id = require(code).getId();
        var clicks = analytics.report(id, from, to);
        var start = from.atStartOfDay().atOffset(ZoneOffset.UTC);
        var end = to.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);
        String window = " from click_visit where link_id=? and visited_at>=? and visited_at<?";
        var totals = db.queryForObject("select count(*), count(distinct visitor_id)" + window,
                (row, index) -> new VisitTotals(row.getLong(1), row.getLong(2)), id, start, end);
        var referrers = db.query("select referrer, count(*) as visits" + window
                        + " group by referrer order by visits desc, referrer asc limit 100",
                (row, index) -> new ReferrerCount(row.getString(1), row.getLong(2)), id, start, end);
        return new PeriodActivity(clicks, totals.visits(), totals.unique(), referrers);
    }

    private record VisitTotals(long visits, long unique) {}

    public List<LinkAnalytics.RankedLink> ranking(LocalDate from, LocalDate to, int limit) {
        return analytics.personalTopLinks(owner(), from, to, limit);
    }

    private Map<String,Long> counts(long id, String column) {
        Map<String,Long> counts = new LinkedHashMap<>();
        db.query("select " + column + ",count(*) from click_visit where link_id=? group by " + column
                + " order by 2 desc,1 limit 100", row -> { counts.put(row.getString(1),row.getLong(2)); }, id);
        return counts;
    }
}
