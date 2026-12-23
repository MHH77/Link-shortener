package org.mhh.service;

import com.github.benmanes.caffeine.cache.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Set;

@Component
public class DestinationHealth {
    private final Set<String> hosts;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final AsyncLoadingCache<String, Boolean> failures = Caffeine.newBuilder()
            .maximumSize(2048).refreshAfterWrite(Duration.ofSeconds(30)).expireAfterWrite(Duration.ofMinutes(5))
            .buildAsync((String target, java.util.concurrent.Executor executor) ->
                    client.sendAsync(HttpRequest.newBuilder(URI.create(target)).timeout(Duration.ofSeconds(3))
                            .method("HEAD", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.discarding())
                            .handle((response, error) -> error != null || response.statusCode() >= 500
                                    || response.statusCode() == 404 || response.statusCode() == 410));

    public DestinationHealth(@Value("${FAILOVER_HTTPS_HOSTS:}") Set<String> hosts) {
        this.hosts = hosts;
    }

    public boolean unavailable(String target) {
        URI uri = URI.create(target);
        return "https".equalsIgnoreCase(uri.getScheme()) && (uri.getPort() == -1 || uri.getPort() == 443)
                && hosts.contains(uri.getHost().toLowerCase(java.util.Locale.ROOT))
                && failures.get(target).getNow(false);
    }
}
