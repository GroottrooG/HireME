package com.grootlabs.hireme.crawler.ats.lever;

import static com.grootlabs.hireme.crawler.ats.client.JobJson.mapArray;
import static com.grootlabs.hireme.crawler.ats.client.JobJson.requiredText;

import com.grootlabs.hireme.crawler.ats.AtsAdapter;
import com.grootlabs.hireme.crawler.ats.Board;
import com.grootlabs.hireme.crawler.ats.FetchResult;
import com.grootlabs.hireme.crawler.ats.client.JobBoardClient;
import com.grootlabs.hireme.crawler.company.AtsType;
import com.grootlabs.hireme.schemas.RawJob;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Lever's public Postings API. */
@Component
public class LeverAdapter implements AtsAdapter {

    private final JobBoardClient client;
    private final String baseUrl;

    public LeverAdapter(JobBoardClient client, @Value("${crawler.lever.url}") String baseUrl) {
        this.client = client;
        this.baseUrl = baseUrl;
    }

    @Override
    public AtsType type() {
        return AtsType.LEVER;
    }

    @Override
    public FetchResult fetch(Board board) {
        // The response is the list of jobs itself, with nothing around it.
        String url = baseUrl + "/" + board.slug() + "?mode=json";
        return client.fetch(url, root -> mapArray(root, LeverAdapter::toRawJob));
    }

    private static RawJob toRawJob(JsonNode job) {
        return RawJob.newBuilder()
                .setExternalId(requiredText(job, "id"))
                .setTitle(requiredText(job, "text"))
                .setLocation(job.path("categories").path("location").asString(""))
                .setUrl(requiredText(job, "hostedUrl"))
                .setPostedAt(postedAt(job))
                .setRawJson(job.toString())
                .build();
    }

    private static Instant postedAt(JsonNode job) {
        JsonNode createdAt = job.path("createdAt");
        return createdAt.isNumber() ? Instant.ofEpochMilli(createdAt.longValue()) : null;
    }
}
