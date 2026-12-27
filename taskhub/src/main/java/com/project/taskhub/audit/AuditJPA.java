package com.project.taskhub.audit;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "auditTime")
public class AuditJPA {
    @Bean
    Clock businessClock() {
        return Clock.tick(
                Clock.system(ZoneId.of("America/Sao_Paulo")), ChronoUnit.MICROS.getDuration());
    }

    @Bean
    DateTimeProvider auditTime(Clock clock) {
        return () -> Optional.of(LocalDateTime.now(clock));
    }
}
