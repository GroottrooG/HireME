package com.grootlabs.hireme.differ;

import com.grootlabs.hireme.schemas.EventSchemas;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
class KafkaConfig {

    static {
        // Avro only loads event classes that we trust, so this must happen before the first event.
        EventSchemas.trust();
    }

    /**
     * Tries an event 5 times, a second apart, then logs it and goes on to the next. Skipping one does no lasting
     * harm: the board's next poll has the full list of jobs again.
     */
    @Bean
    DefaultErrorHandler errorHandler() {
        return new DefaultErrorHandler(new FixedBackOff(1000, 4));
    }
}
