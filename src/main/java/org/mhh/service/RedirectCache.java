package org.mhh.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RedirectCache {
    public record Target(long id, String destination) {}
    private final Cache<String, Target> entries;

    public RedirectCache(@Value("${app.redirect-cache-size:10000}") int capacity) {
        entries = Caffeine.newBuilder().maximumSize(capacity).expireAfterAccess(Duration.ofMinutes(10)).build();
    }

    public Target lookup(String code) {
        return entries.getIfPresent(code);
    }

    public void remember(String code, Target target) {
        entries.put(code, target);
    }

    public void rememberAfterCommit(String code, long id, String destination) {
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        remember(code, new Target(id, destination));
                    }
                });
    }

    public void invalidate(String code) {
        entries.invalidate(code);
    }
}
