package com.grootlabs.hireme.crawler.schedule;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on {@code @Scheduled} methods. Tests switch it off so that they never poll real job boards. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "crawler.scheduling.enabled", matchIfMissing = true)
class SchedulingConfig {}
