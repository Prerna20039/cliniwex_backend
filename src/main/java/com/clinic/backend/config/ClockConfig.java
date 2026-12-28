package com.clinic.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** "Today" means the clinic's day, not the server's (Render runs in UTC). */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(@Value("${clinic.zone}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
