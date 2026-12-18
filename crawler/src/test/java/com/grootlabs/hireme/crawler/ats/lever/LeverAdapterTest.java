package com.grootlabs.hireme.crawler.ats.lever;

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

class LeverAdapterTest {

    @RegisterExtension
    static final WireMockExtension SITE = WireMockExtension.newInstance().build();

    @Test
    void readsEveryJobFromARealResponse() throws Exception {
        FetchResult result =
                fetch(new ClassPathResource("fixtures/lever-cred.json").getContentAsString(StandardCharsets.UTF_8));

        assertThat(result.error()).isNull();
        assertThat(result.httpStatus()).isEqualTo(200);
        assertThat(result.jobs()).hasSize(14);
        assertThat(result.jobs()).extracting(RawJob::getExternalId).doesNotHaveDuplicates();

        RawJob first = result.jobs().getFirst();
        assertThat(first.getExternalId()).isEqualTo("af4cc539-ea8b-4405-8067-2d7d729c9759");
        assertThat(first.getTitle()).isEqualTo("area collections manager chennai- flows");
        assertThat(first.getLocation()).isEqualTo("tamil nadu");
        assertThat(first.getUrl()).isEqualTo("https://jobs.lever.co/cred/af4cc539-ea8b-4405-8067-2d7d729c9759");
        assertThat(first.getPostedAt()).isEqualTo(Instant.parse("2026-08-21T10:33:21.605Z"));
        assertThat(first.getRawJson()).contains("\"hostedUrl\":");
    }

    @Test
    void acceptsAJobWithoutLocationOrDate() {
        FetchResult result = fetch("""
                [{"id": "1", "text": "Java Developer", "hostedUrl": "https://example.com/1"}]
                """);

        assertThat(result.jobs()).singleElement().satisfies(job -> {
            assertThat(job.getExternalId()).isEqualTo("1");
            assertThat(job.getLocation()).isEmpty();
            assertThat(job.getPostedAt()).isNull();
        });
    }

    @Test
    void anEmptyBoardIsASuccess() {
        FetchResult result = fetch("[]");

        assertThat(result.succeeded()).isTrue();
        assertThat(result.jobs()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"ok\": false}", "[{\"id\": \"1\"}]"})
    void aChangedFormatIsAFailureAndNotAnEmptyBoard(String json) {
        FetchResult result = fetch(json);

        assertThat(result.succeeded()).isFalse();
        assertThat(result.error()).contains("Unexpected response");
    }

    private static FetchResult fetch(String json) {
        SITE.stubFor(get("/cred?mode=json").willReturn(okJson(json)));
        var http = new HttpProperties(Duration.ofSeconds(5), Duration.ofSeconds(10), "crawler@example.com");
        var adapter = new LeverAdapter(new JobBoardClient(http, new JsonMapper()), SITE.baseUrl());
        return adapter.fetch(new Board("example.com", AtsType.LEVER, "cred"));
    }
}
