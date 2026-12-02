package org.mhh.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.mhh.domain.ModerationState;
import org.mhh.repository.UrlRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ModerationMetrics {
    @Bean
    MeterBinder reportQueueSize(UrlRepository links) {
        return registry -> Gauge.builder("links.reports.pending", links,
                        repository -> repository.countByModerationState(ModerationState.REPORTED))
                .description("Links awaiting moderator review").register(registry);
    }
}
