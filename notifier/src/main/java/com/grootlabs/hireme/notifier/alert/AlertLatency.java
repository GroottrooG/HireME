package com.grootlabs.hireme.notifier.alert;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.HistogramSnapshot;
import io.micrometer.core.instrument.distribution.ValueAtPercentile;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Measures how long alerts take, from when we first saw a job until the channel accepted the alert. */
@Slf4j
@Component
class AlertLatency {

    private final Timer timer;

    AlertLatency(MeterRegistry registry) {
        // Percentiles of the last hour, to match the hourly log. By default Micrometer forgets values within minutes.
        this.timer = Timer.builder("alert.latency")
                .description("From first seeing a job to sending the alert")
                .publishPercentiles(0.5, 0.95)
                .distributionStatisticExpiry(Duration.ofHours(1))
                .register(registry);
    }

    void record(Duration latency) {
        timer.record(latency);
    }

    @Scheduled(initialDelay = 1, fixedRate = 1, timeUnit = TimeUnit.HOURS)
    void logPercentiles() {
        HistogramSnapshot snapshot = timer.takeSnapshot();
        if (snapshot.max() == 0) {
            return; // no alerts in the last hour: "p50=0 ms" would look like a very fast hour
        }
        double p50Ms = 0.0;
        double p95Ms = 0.0;

        for (ValueAtPercentile vp : snapshot.percentileValues()) {
            if (vp.percentile() == 0.5) {
                p50Ms = vp.value(TimeUnit.MILLISECONDS);
            } else if (vp.percentile() == 0.95) {
                p95Ms = vp.value(TimeUnit.MILLISECONDS);
            }
        }
        // Percentiles and max are of the last hour. Micrometer's count is since start-up.
        log.info(
                "Alert latency in the last hour: p50={} ms, p95={} ms, max={} ms ({} alerts since start-up)",
                Math.round(p50Ms),
                Math.round(p95Ms),
                Math.round(snapshot.max(TimeUnit.MILLISECONDS)),
                snapshot.count());
    }
}
