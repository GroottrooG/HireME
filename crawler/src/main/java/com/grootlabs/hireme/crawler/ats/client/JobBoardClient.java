package com.grootlabs.hireme.crawler.ats.client;

import com.grootlabs.hireme.crawler.ats.FetchResult;
import com.grootlabs.hireme.schemas.RawJob;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Downloads a job board's JSON. Shared by all adapters, so they behave the same when something goes wrong. */
@Slf4j
@Component
@EnableConfigurationProperties(HttpProperties.class)
public class JobBoardClient {

    private final HttpClient http;
    private final JsonMapper json;
    private final Duration requestTimeout;
    private final String userAgent;

    public JobBoardClient(HttpProperties properties, JsonMapper json) {
        this.http = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.json = json;
        this.requestTimeout = properties.requestTimeout();
        this.userAgent = userAgent(properties.contactEmail());
    }

    /**
     * Never throws: any problem comes back as a failed result.
     *
     * @param readJobs turns the JSON into jobs; it should throw if the JSON is not what it expects
     */
    public FetchResult fetch(String url, Function<JsonNode, List<RawJob>> readJobs) {
        HttpResponse<String> response;
        try {
            response = send(url);
        } catch (InterruptedException e) {
            // Keep the signal, so the code that called us also knows it was asked to stop.
            Thread.currentThread().interrupt();
            return FetchResult.failed(FetchResult.NO_RESPONSE, "Interrupted while fetching " + url);
        } catch (TimeoutException e) {
            return FetchResult.failed(
                    FetchResult.NO_RESPONSE, "No full response within " + requestTimeout + " from " + url);
        } catch (ExecutionException e) {
            return FetchResult.failed(FetchResult.NO_RESPONSE, "Could not reach " + url + ": " + e.getCause());
        } catch (IllegalArgumentException e) {
            return FetchResult.failed(FetchResult.NO_RESPONSE, "Not a valid address: " + url);
        }

        int status = response.statusCode();
        if (status != 200) {
            return FetchResult.failed(status, "HTTP " + status + " from " + url);
        }
        try {
            List<RawJob> jobs = readJobs.apply(json.readTree(response.body()));
            return FetchResult.success(
                    status, response.headers().firstValue("ETag").orElse(null), lastModified(response), jobs);
        } catch (RuntimeException e) {
            return FetchResult.failed(status, "Unexpected response from " + url + ": " + e);
        }
    }

    private HttpResponse<String> send(String url) throws InterruptedException, ExecutionException, TimeoutException {
        var request = HttpRequest.newBuilder(URI.create(url))
                .header("Accept", "application/json")
                .header("User-Agent", userAgent)
                .build();
        var response = http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        try {
            // HttpRequest's own timeout stops counting once the headers arrive. This one also covers a slow body.
            return response.get(requestTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } finally {
            // Closes the connection if we gave up waiting; does nothing if the response is complete.
            response.cancel(true);
        }
    }

    private static Instant lastModified(HttpResponse<?> response) {
        try {
            return response.headers()
                    .firstValue("Last-Modified")
                    .map(date -> ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME)
                            .toInstant())
                    .orElse(null);
        } catch (DateTimeParseException e) {
            // Only a hint for caching, so a malformed date is no reason to lose the jobs.
            return null;
        }
    }

    private static String userAgent(String contactEmail) {
        if (!StringUtils.hasText(contactEmail)) {
            log.warn("CRAWLER_CONTACT_EMAIL is not set, so job boards have no way to contact us");
            return "HireMeCrawler/0.1";
        }
        return "HireMeCrawler/0.1 (contact: " + contactEmail + ")";
    }
}
