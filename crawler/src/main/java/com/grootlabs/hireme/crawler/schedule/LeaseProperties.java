package com.grootlabs.hireme.crawler.schedule;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How a crawler reserves boards.
 *
 * @param owner this crawler's name, different for every running instance
 * @param duration how long a board stays reserved if it is never given back
 */
@ConfigurationProperties("crawler.lease")
record LeaseProperties(String owner, Duration duration) {

    LeaseProperties {
        if (owner == null || owner.isBlank()) {
            throw new IllegalArgumentException("crawler.lease.owner is missing");
        }
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException("crawler.lease.duration must be more than zero, but is " + duration);
        }
    }
}
