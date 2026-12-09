import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.*;

class RedirectCapacity {
    public static void main(String[] args) throws Exception {
        URI base = URI.create(args[0]);
        if (!"127.0.0.1".equals(base.getHost())) throw new IllegalArgumentException("Expected loopback");
        int links = Integer.parseInt(args[1]), requests = Integer.parseInt(args[2]), workers = Integer.parseInt(args[3]);
        HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        long[] latency = new long[requests];
        int errors = 0;
        long start = System.nanoTime();
        try {
            var completed = new ExecutorCompletionService<Boolean>(pool);
            for (int index = 0; index < requests; index++) {
                final int sample = index, link = index % links;
                completed.submit(() -> {
                    var request = HttpRequest.newBuilder(base.resolve("/@capacity-" + link))
                            .timeout(Duration.ofSeconds(10)).build();
                    long sent = System.nanoTime();
                    try {
                        var response = client.send(request, HttpResponse.BodyHandlers.discarding());
                        return response.statusCode() == 302 && response.headers().firstValue("Location")
                                .orElse("").equals("https://example.org/capacity/" + link);
                    } finally {
                        latency[sample] = System.nanoTime() - sent;
                    }
                });
            }
            for (int index = 0; index < requests; index++) {
                try { if (!completed.take().get()) errors++; }
                catch (ExecutionException ex) { errors++; }
            }
        } finally {
            pool.shutdownNow();
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        Arrays.sort(latency);
        System.out.printf(Locale.ROOT, "links=%d requests=%d workers=%d errors=%d req/s=%.1f p95_ms=%.1f%n",
                links, requests, workers, errors, requests / seconds, latency[(int)Math.ceil(requests * .95) - 1] / 1e6);
        if (errors > 0) throw new IllegalStateException("Unexpected redirect responses or transport failures");
    }
}
