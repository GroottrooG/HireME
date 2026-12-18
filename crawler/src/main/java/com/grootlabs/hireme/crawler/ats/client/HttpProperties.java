package com.grootlabs.hireme.crawler.ats.client;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How we call job boards.
 *
 * @param requestTimeout the limit for the whole request, including reading the body
 * @param contactEmail sent in the User-Agent so that a site can reach us
 */
@ConfigurationProperties("crawler.http")
public record HttpProperties(Duration connectTimeout, Duration requestTimeout, String contactEmail) {}
