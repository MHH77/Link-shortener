package org.mhh.serviceImpl;

import lombok.RequiredArgsConstructor;
import org.mhh.exception.UrlNotFoundException;
import org.mhh.repository.UrlRepository;
import org.mhh.service.ClickTrackingService;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClickTrackingServiceImpl implements ClickTrackingService {
    private final UrlRepository urlRepository;
    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public boolean trackIfCurrent(String code, org.mhh.service.RedirectCache.Target target) {
        int counted = jdbc.update("""
                update url set click_count = click_count + 1
                 where owner_id is null and max_clicks is null and enabled and id = ? and short_code = ? and original_url = ?
                   and (moderation_state is null or moderation_state <> 'DISABLED')
                   and (expiration_date is null or expiration_date > current_timestamp)
                """, target.id(), code, target.destination());
        if (counted == 0) return false;
        recordDay(target.id());
        return true;
    }

    @Override
    @Transactional
    public void trackClick(Long urlId) {
        if (urlRepository.incrementClickCount(urlId) == 0) {
            throw new UrlNotFoundException("URL not found: " + urlId);
        }
        recordDay(urlId);
    }

    private void recordDay(long urlId) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (jdbc.update("update daily_click set clicks = clicks + 1 where link_id = ? and click_day = ?", urlId, today) == 0) {
            jdbc.update("insert into daily_click(link_id, click_day, clicks) values (?, ?, 1)", urlId, today);
        }
    }
}
