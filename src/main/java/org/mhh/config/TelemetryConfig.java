package org.mhh.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
class TelemetryConfig {
    @Bean
    ThreadPoolTaskExecutor telemetryExecutor(io.micrometer.core.instrument.MeterRegistry metrics) {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("click-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(2048);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.setRejectedExecutionHandler((task, pool) -> metrics.counter("click.telemetry.dropped").increment());
        return executor;
    }
}
