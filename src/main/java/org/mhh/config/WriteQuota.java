package org.mhh.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public final class WriteQuota implements HandlerInterceptor {
    private static final int MAX_CLIENTS = 10000;
    private final Map<String, ArrayDeque<Long>> counts = new LinkedHashMap<>(128, 0.75f, true);
    private final int limit;

    public WriteQuota(@Value("${app.writes-per-minute:30}") int limit) {
        if (limit < 1) throw new IllegalArgumentException("Write quota must be positive");
        this.limit = limit;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (java.util.Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) return true;
        var actor = request.getUserPrincipal();
        String key = actor == null ? "ip:" + request.getRemoteAddr() : "user:" + actor.getName();
        long wait = retryAfter(key, System.currentTimeMillis() / 1000);
        if (wait == 0) return true;
        response.setStatus(429);
        response.setHeader("Retry-After", Long.toString(wait));
        throw new org.mhh.auth.ApiFailure(429, "RATE_LIMIT_EXCEEDED");
    }

    synchronized long retryAfter(String address, long second) {
        var clients = counts.values().iterator();
        while (clients.hasNext() && clients.next().getLast() <= second - 60) clients.remove();
        var hits = counts.get(address);
        if (hits == null) {
            if (counts.size() >= MAX_CLIENTS) return 60;
            hits = new ArrayDeque<>();
            counts.put(address, hits);
        }
        while (!hits.isEmpty() && hits.getFirst() <= second - 60) hits.removeFirst();
        if (hits.size() >= limit) return hits.getFirst() + 60 - second;
        hits.addLast(second);
        return 0;
    }
}
