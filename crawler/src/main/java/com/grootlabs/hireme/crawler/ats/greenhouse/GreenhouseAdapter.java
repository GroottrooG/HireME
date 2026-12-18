package com.grootlabs.hireme.crawler.ats.greenhouse;

import static com.grootlabs.hireme.crawler.ats.client.JobJson.mapArray;
import static com.grootlabs.hireme.crawler.ats.client.JobJson.requiredText;

import com.grootlabs.hireme.crawler.ats.AtsAdapter;
import com.grootlabs.hireme.crawler.ats.Board;
import com.grootlabs.hireme.crawler.ats.FetchResult;
import com.grootlabs.hireme.crawler.ats.client.JobBoardClient;
import com.grootlabs.hireme.crawler.company.AtsType;
import com.grootlabs.hireme.schemas.RawJob;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Greenhouse's public Job Board API. */
@Component
public class GreenhouseAdapter implements AtsAdapter {

    private final JobBoardClient client;
    private final String baseUrl;

    public GreenhouseAdapter(JobBoardClient client, @Value("${crawler.greenhouse.url}") String baseUrl) {
        this.client = client;
        this.baseUrl = baseUrl;
    }

    @Override
    public AtsType type() {
        return AtsType.GREENHOUSE;
    }

    @Override
    public FetchResult fetch(Board board) {
        // content=true adds the job description, which ends up in rawJson.
        String url = baseUrl + "/" + board.slug() + "/jobs?content=true";
        return client.fetch(url, root -> mapArray(root.path("jobs"), GreenhouseAdapter::toRawJob));
    }

    private static RawJob toRawJob(JsonNode job) {
        return RawJob.newBuilder()
                .setExternalId(requiredText(job, "id"))
                .setTitle(requiredText(job, "title"))
                .setLocation(job.path("location").path("name").asString(""))
                .setUrl(requiredText(job, "absolute_url"))
                .setPostedAt(postedAt(job))
                .setRawJson(job.toString())
                .build();
    }

    private static Instant postedAt(JsonNode job) {
        // Not updated_at: that changes whenever the job is edited.
        String firstPublished = job.path("first_published").asString("");
        return firstPublished.isEmpty()
                ? null
                : OffsetDateTime.parse(firstPublished).toInstant();
    }
}
