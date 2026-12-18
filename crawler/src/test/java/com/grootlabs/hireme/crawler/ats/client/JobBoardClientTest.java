package com.grootlabs.hireme.crawler.ats.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.grootlabs.hireme.crawler.ats.FetchResult;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class JobBoardClientTest {

    private static final Duration LONG = Duration.ofSeconds(10);
    private static final Duration SHORT = Duration.ofMillis(300);

    @RegisterExtension
    static final WireMockExtension SITE = WireMockExtension.newInstance().build();

    @Test
    void returnsTheHeadersUsedForCaching() {
        FetchResult result = fetch(
                LONG,
                okJson("[]").withHeader("ETag", "\"v1\"").withHeader("Last-Modified", "Sat, 19 Dec 2026 10:15:30 GMT"));

        assertThat(result)
                .isEqualTo(FetchResult.success(200, "\"v1\"", Instant.parse("2026-12-19T10:15:30Z"), List.of()));
    }

    @Test
    void ignoresAMalformedLastModified() {
        FetchResult result = fetch(LONG, okJson("[]").withHeader("Last-Modified", "yesterday"));

        assertThat(result.succeeded()).isTrue();
        assertThat(result.lastModified()).isNull();
    }

    @Test
    void saysWhoIsCalling() {
        fetch(LONG, okJson("[]"));

        SITE.verify(getRequestedFor(urlEqualTo("/jobs"))
                .withHeader("User-Agent", equalTo("HireMeCrawler/0.1 (contact: crawler@example.com)")));
    }

    @ParameterizedTest
    @ValueSource(ints = {403, 404, 429, 500})
    void anErrorStatusIsAFailure(int status) {
        assertFailed(fetch(LONG, aResponse().withStatus(status)), status, "HTTP " + status);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "", "{\"jobs\": ["})
    void brokenJsonIsAFailure(String body) {
        assertFailed(fetch(LONG, okJson(body)), 200, "Unexpected response");
    }

    @Test
    void aSiteThatDoesNotAnswerInTimeIsAFailure() {
        assertFailed(fetch(SHORT, okJson("[]").withFixedDelay(3_000)), FetchResult.NO_RESPONSE, "No full response");
    }

    @Test
    void aSiteThatSendsTheBodyTooSlowlyIsAFailure() {
        assertFailed(
                fetch(SHORT, okJson("[         ]").withChunkedDribbleDelay(5, 3_000)),
                FetchResult.NO_RESPONSE,
                "No full response");
    }

    @Test
    void anUnreachableSiteIsAFailure() throws Exception {
        int unusedPort;
        try (var socket = new ServerSocket(0)) {
            unusedPort = socket.getLocalPort();
        }

        assertFailed(
                fetch(LONG, "http://localhost:" + unusedPort + "/jobs"), FetchResult.NO_RESPONSE, "Could not reach");
    }

    @Test
    void anInvalidAddressIsAFailure() {
        assertFailed(fetch(LONG, "http://localhost/not a slug"), FetchResult.NO_RESPONSE, "Not a valid address");
    }

    @Test
    void keepsTheInterruptSignal() {
        Thread.currentThread().interrupt();

        FetchResult result = fetch(LONG, okJson("[]").withFixedDelay(1_000));

        // Also clears the flag, so it does not leak into the next test.
        assertThat(Thread.interrupted()).isTrue();
        assertFailed(result, FetchResult.NO_RESPONSE, "Interrupted");
    }

    private static FetchResult fetch(Duration timeout, ResponseDefinitionBuilder response) {
        SITE.stubFor(get("/jobs").willReturn(response));
        return fetch(timeout, SITE.baseUrl() + "/jobs");
    }

    private static FetchResult fetch(Duration timeout, String url) {
        var client = new JobBoardClient(new HttpProperties(LONG, timeout, "crawler@example.com"), new JsonMapper());
        return client.fetch(url, root -> JobJson.mapArray(root, job -> null));
    }

    private static void assertFailed(FetchResult result, int status, String error) {
        assertThat(result.succeeded()).isFalse();
        assertThat(result.httpStatus()).isEqualTo(status);
        assertThat(result.jobs()).isEmpty();
        assertThat(result.error()).contains(error);
    }
}
