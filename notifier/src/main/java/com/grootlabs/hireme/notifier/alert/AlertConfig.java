package com.grootlabs.hireme.notifier.alert;

import com.grootlabs.hireme.schemas.EventSchemas;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@EnableScheduling
class AlertConfig {

    static {
        // Avro only loads event classes that we trust, so this must happen before the first event.
        EventSchemas.trust();
    }

    /**
     * Tries an alert 5 times, a second apart, then logs it and goes on to the next. Not for ever: a user who blocked
     * the bot will never get it, and must not hold up the others.
     */
    @Bean
    DefaultErrorHandler errorHandler() {
        return new DefaultErrorHandler(new FixedBackOff(1000, 4));
    }
}
