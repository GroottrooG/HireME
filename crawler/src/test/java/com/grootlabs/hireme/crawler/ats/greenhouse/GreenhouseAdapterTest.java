package com.grootlabs.hireme.crawler.ats.greenhouse;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.grootlabs.hireme.crawler.ats.Board;
import com.grootlabs.hireme.crawler.ats.FetchResult;
import com.grootlabs.hireme.crawler.ats.client.HttpProperties;
import com.grootlabs.hireme.crawler.ats.client.JobBoardClient;
import com.grootlabs.hireme.crawler.company.AtsType;
import com.grootlabs.hireme.schemas.RawJob;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

class GreenhouseAdapterTest {

    @RegisterExtension
    static final WireMockExtension SITE = WireMockExtension.newInstance().build();

    @Test
    void readsEveryJobFromARealResponse() throws Exception {
        FetchResult result = fetch(
                new ClassPathResource("fixtures/greenhouse-groww.json").getContentAsString(StandardCharsets.UTF_8));

        assertThat(result.error()).isNull();
        assertThat(result.httpStatus()).isEqualTo(200);
        assertThat(result.jobs()).hasSize(10);
        assertThat(result.jobs()).extracting(RawJob::getExternalId).doesNotHaveDuplicates();

        RawJob first = result.jobs().getFirst();
        assertThat(first.getExternalId()).isEqualTo("4970739101");
        assertThat(first.getTitle()).isEqualTo("Assistant Manager - Internal Audit");
        assertThat(first.getLocation()).isEqualTo("Bengaluru-VTP, India");
        assertThat(first.getUrl()).isEqualTo("https://job-boards.eu.greenhouse.io/groww/jobs/4970739101");
        assertThat(first.getPostedAt()).isEqualTo(Instant.parse("2026-09-14T07:49:28Z"));
        assertThat(first.getRawJson()).contains("\"content\":");
    }

    @Test
    void acceptsAJobWithoutLocationOrDate() {
        FetchResult result = fetch("""
                {"jobs": [{"id": 1, "title": "Java Developer", "absolute_url": "https://example.com/1"}]}
                """);

        assertThat(result.jobs()).singleElement().satisfies(job -> {
            assertThat(job.getExternalId()).isEqualTo("1");
            assertThat(job.getLocation()).isEmpty();
            assertThat(job.getPostedAt()).isNull();
        });
    }

    @Test
    void anEmptyBoardIsASuccess() {
        FetchResult result = fetch("{\"jobs\": []}");

        assertThat(result.succeeded()).isTrue();
        assertThat(result.jobs()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "[]", "{\"jobs\": {}}", "{\"jobs\": [{\"id\": 1}]}"})
    void aChangedFormatIsAFailureAndNotAnEmptyBoard(String json) {
        FetchResult result = fetch(json);

        assertThat(result.succeeded()).isFalse();
        assertThat(result.error()).contains("Unexpected response");
    }

    private static FetchResult fetch(String json) {
        SITE.stubFor(get("/groww/jobs?content=true").willReturn(okJson(json)));
        var http = new HttpProperties(Duration.ofSeconds(5), Duration.ofSeconds(10), "crawler@example.com");
        var adapter = new GreenhouseAdapter(new JobBoardClient(http, new JsonMapper()), SITE.baseUrl());
        return adapter.fetch(new Board("example.com", AtsType.GREENHOUSE, "groww"));
    }
}
