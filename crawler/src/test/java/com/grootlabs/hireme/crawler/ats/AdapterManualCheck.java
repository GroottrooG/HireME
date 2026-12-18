package com.grootlabs.hireme.crawler.ats;

import com.grootlabs.hireme.crawler.ats.client.HttpProperties;
import com.grootlabs.hireme.crawler.ats.client.JobBoardClient;
import com.grootlabs.hireme.crawler.ats.greenhouse.GreenhouseAdapter;
import com.grootlabs.hireme.crawler.ats.lever.LeverAdapter;
import java.time.Duration;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** Calls the real sites. Run main by hand; the build never runs it. */
class AdapterManualCheck {

    public static void main(String[] args) {
        var http = new HttpProperties(
                Duration.ofSeconds(5), Duration.ofSeconds(10), System.getenv("CRAWLER_CONTACT_EMAIL"));
        var client = new JobBoardClient(http, new JsonMapper());
        check(
                new GreenhouseAdapter(client, "https://boards-api.greenhouse.io/v1/boards"),
                List.of("groww", "inmobi", "stripe", "no-such-company-xyz"));
        check(
                new LeverAdapter(client, "https://api.lever.co/v0/postings"),
                List.of("cred", "meesho", "paytm", "no-such-company-xyz"));
    }

    private static void check(AtsAdapter adapter, List<String> slugs) {
        for (String slug : slugs) {
            long start = System.nanoTime();
            FetchResult result = adapter.fetch(new Board(slug, adapter.type(), slug));
            long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();
            long rawJsonKb = result.jobs().stream()
                            .mapToLong(job -> job.getRawJson().length())
                            .sum()
                    / 1024;
            System.out.printf(
                    "%s %s: status=%d jobs=%d rawJson=%dKB time=%dms error=%s%n",
                    adapter.type(), slug, result.httpStatus(), result.jobs().size(), rawJsonKb, millis, result.error());
            result.jobs().stream()
                    .limit(2)
                    .forEach(job -> System.out.printf(
                            "    %s | %s | %s | %s%n",
                            job.getTitle(), job.getLocation(), job.getPostedAt(), job.getUrl()));
        }
    }
}
