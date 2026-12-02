package org.mhh.service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LinkAnalytics {
    private final JdbcTemplate jdbc;

    public record DailyClicks(LocalDate day, long clicks) {}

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
