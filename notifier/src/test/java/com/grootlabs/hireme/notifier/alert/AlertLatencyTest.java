package com.grootlabs.hireme.notifier.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.micrometer.core.instrument.MockClock;
import io.micrometer.core.instrument.distribution.ValueAtPercentile;
import io.micrometer.core.instrument.simple.SimpleConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class AlertLatencyTest {

    private final MockClock clock = new MockClock();
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry(SimpleConfig.DEFAULT, clock);
    private final AlertLatency latency = new AlertLatency(registry);

    @Test
    void stillKnowsP50AndP95HalfAnHourLater() {
        for (int seconds = 1; seconds <= 100; seconds++) {
            latency.record(Duration.ofSeconds(seconds));
        }

        clock.add(Duration.ofMinutes(30));

        Map<Double, Double> percentiles = percentilesInSeconds();
        assertThat(percentiles).containsOnlyKeys(0.5, 0.95);
        assertThat(percentiles.get(0.5)).isCloseTo(50, within(5.0));
        assertThat(percentiles.get(0.95)).isCloseTo(95, within(5.0));
    }

    @Test
    void loggingWorksWithAndWithoutAlerts() {
        latency.logPercentiles();

        latency.record(Duration.ofSeconds(3));
        latency.logPercentiles();
    }

    private Map<Double, Double> percentilesInSeconds() {
        ValueAtPercentile[] values =
                registry.get("alert.latency").timer().takeSnapshot().percentileValues();
        return Arrays.stream(values)
                .collect(Collectors.toMap(ValueAtPercentile::percentile, value -> value.value(TimeUnit.SECONDS)));
    }
}
