package com.grootlabs.hireme.matcher;

import com.grootlabs.hireme.schemas.EventSchemas;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@EnableScheduling
class MatcherConfig {

    static {
        // Avro only loads event classes that we trust, so this must happen before the first event.
        EventSchemas.trust();
    }

    /** The time as a bean, so that tests can fix it instead of calling Instant.now(). */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * Tries an event 30 times, 2 seconds apart, then logs it and goes on. Longer than in the differ, because a skipped
     * job is lost here: the differ reports a new job only once.
     */
    @Bean
    DefaultErrorHandler errorHandler() {
        return new DefaultErrorHandler(new FixedBackOff(2000, 29));
    }
}
