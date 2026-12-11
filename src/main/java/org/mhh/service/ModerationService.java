package org.mhh.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mhh.domain.ModerationState;
import org.mhh.domain.Url;
import org.mhh.exception.UrlNotFoundException;
import org.mhh.repository.UrlRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModerationService {
    private final UrlRepository links;
    private final RedirectCache redirectCache;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Transactional
    public void report(String code) {
        Url link = locked(code);
        if (link.getModerationState() == null || link.getModerationState() == ModerationState.ACTIVE) {
            link.setModerationState(ModerationState.REPORTED);
            log.info("event=link_reported linkId={}", link.getId());
        }
    }

    @Transactional(readOnly = true)
    public List<String> pending(int page) {
        return links.reportedCodes(PageRequest.of(page, 50));
    }

    public record Decision(long id, long linkId, String previousState, String nextState,
                           java.time.OffsetDateTime decidedAt) {}

    public record Preview(String originalUrl, ModerationState state, java.time.ZonedDateTime expirationDate,
                          long clickCount) {}

    @Transactional(readOnly = true)
    public Preview preview(String code) {
        Url link = links.findByShortCode(code).orElseThrow(() -> new UrlNotFoundException("Link not found"));
        return new Preview(link.getOriginalUrl(),
                link.getModerationState() == null ? ModerationState.ACTIVE : link.getModerationState(),
                link.getExpirationDate(), link.getClickCount());
    }

    @Transactional(readOnly = true)
    public List<Decision> decisions(Long beforeId) {
        String query = "select id, link_id, previous_state, next_state, decided_at from moderation_decision"
                + (beforeId == null ? "" : " where id < ?") + " order by id desc limit 50";
        return jdbc.query(query, (row, index) -> new Decision(row.getLong(1), row.getLong(2),
                row.getString(3), row.getString(4), row.getObject(5, java.time.OffsetDateTime.class)),
                beforeId == null ? new Object[0] : new Object[]{beforeId});
    }

    @Transactional
    public void review(String code, boolean disabled, String expectedDestination) {
        Url link = locked(code);
        if (expectedDestination != null && !expectedDestination.equals(link.getOriginalUrl())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Destination changed; review the current destination.");
        }
        ModerationState next = disabled ? ModerationState.DISABLED : ModerationState.ACTIVE;
        if (link.getModerationState() != next) {
            jdbc.update("insert into moderation_decision(link_id, previous_state, next_state) values (?, ?, ?)",
                    link.getId(), link.getModerationState() == null ? "ACTIVE" : link.getModerationState().name(), next.name());
            link.setModerationState(next);
            redirectCache.invalidate(code);
            log.info("event=link_reviewed linkId={} state={}", link.getId(), next);
        }
    }

    private Url locked(String code) {
        return links.lockByShortCode(code).orElseThrow(() -> new UrlNotFoundException("Link not found"));
    }
}
