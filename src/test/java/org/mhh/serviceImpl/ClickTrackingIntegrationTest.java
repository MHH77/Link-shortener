package org.mhh.serviceImpl;

import org.junit.jupiter.api.Test;
import org.mhh.domain.Url;
import org.mhh.exception.LinkExpiredException;
import org.mhh.exception.UrlNotFoundException;
import org.mhh.repository.UrlRepository;
import org.mhh.service.UrlService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(showSql = false)
@Import({UrlServiceImpl.class, ClickTrackingServiceImpl.class, org.mhh.service.RedirectCache.class,
        org.mhh.service.DestinationHealth.class, org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ClickTrackingIntegrationTest {
    @Autowired UrlRepository repository;
    @Autowired UrlService service;
    @Autowired org.mhh.service.RedirectCache cache;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void oneClickCannotBeSpentTwice() throws Exception {
        var link = saveLink("one", null);
        jdbc.update("update url set max_clicks=1 where id=?", link.getId());
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<Integer>> visits = new ArrayList<>();
            for (int index = 0; index < 8; index++) visits.add(pool.submit(() -> {
                try {
                    service.getOriginalUrlAndTrackClick("one");
                    return 1;
                } catch (org.mhh.auth.ApiFailure failure) {
                    assertEquals("LINK_BURNED", failure.getMessage());
                    return 0;
                }
            }));
            int successes = 0;
            for (var visit : visits) successes += visit.get(10, TimeUnit.SECONDS);
            assertEquals(1, successes);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentRedirectsEachAddOneClick() throws Exception {
        Url link = saveLink("active", null);
        ExecutorService workers = Executors.newFixedThreadPool(12);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> redirects = new ArrayList<>();
        try {
            for (int request = 0; request < 100; request++) {
                redirects.add(workers.submit(() -> {
                    start.await();
                    return service.getOriginalUrlAndTrackClick("active");
                }));
            }
            start.countDown();
            for (Future<String> redirect : redirects) {
                assertEquals(link.getOriginalUrl(), redirect.get(30, TimeUnit.SECONDS));
            }
            assertEquals(100, service.findByShortCode("active").getClickCount());
            assertEquals(100L, jdbc.queryForObject("select sum(clicks) from daily_click where link_id = ?", Long.class, link.getId()));
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void warmedTargetCannotOverrideCommittedDatabaseState() {
        Url link = saveLink("warm", null);
        String code = link.getShortCode();
        assertEquals(link.getOriginalUrl(), service.getOriginalUrlAndTrackClick(code));
        assertNotNull(cache.lookup(code));
        String replacement = "https://example.org/edited";
        jdbc.update("update url set original_url=? where id=?", replacement, link.getId());
        assertEquals(replacement, service.getOriginalUrlAndTrackClick(code));
        jdbc.update("update url set moderation_state='DISABLED' where id=?", link.getId());
        var gone = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.getOriginalUrlAndTrackClick(code));
        assertEquals(410, gone.getStatusCode().value());
        jdbc.update("update url set moderation_state='ACTIVE' where id=?", link.getId());
        assertEquals(replacement, service.getOriginalUrlAndTrackClick(code));
        jdbc.update("update url set expiration_date=current_timestamp where id=?", link.getId());
        assertThrows(LinkExpiredException.class, () -> service.getOriginalUrlAndTrackClick(code));
        jdbc.update("update url set expiration_date=null where id=?", link.getId());
        assertEquals(replacement, service.getOriginalUrlAndTrackClick(code));
        assertEquals(4, service.findByShortCode(code).getClickCount());
        assertEquals(4L, jdbc.queryForObject("select sum(clicks) from daily_click where link_id=?", Long.class, link.getId()));
        repository.deleteById(link.getId());
        assertThrows(UrlNotFoundException.class, () -> service.getOriginalUrlAndTrackClick(code));
    }

    @Test
    void detailsAndRejectedRedirectsDoNotCount() {
        saveLink("expired", ZonedDateTime.now().minusDays(1));
        service.findByShortCode("expired");
        assertThrows(LinkExpiredException.class, () -> service.getOriginalUrlAndTrackClick("expired"));
        assertThrows(UrlNotFoundException.class, () -> service.getOriginalUrlAndTrackClick("missing"));
        assertEquals(0, repository.findByShortCode("expired").orElseThrow().getClickCount());
    }

    private Url saveLink(String code, ZonedDateTime expiration) {
        Url link = new Url();
        link.setShortCode(code);
        link.setOriginalUrl("https://example.org/" + code);
        link.setExpirationDate(expiration);
        return repository.save(link);
    }
}
