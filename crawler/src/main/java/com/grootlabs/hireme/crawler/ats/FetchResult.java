package com.grootlabs.hireme.crawler.ats;

import com.grootlabs.hireme.schemas.RawJob;
import java.time.Instant;
import java.util.List;

/**
 * What came back from a job board. Check {@link #succeeded()} before using the jobs: an empty list from a
 * failed fetch does not mean that the company has no jobs.
 *
 * @param httpStatus the status the site answered with, or {@link #NO_RESPONSE}
 * @param etag the version of the response, or null if the site sent none
 * @param lastModified null if the site sent none
 * @param error what went wrong, or null if the fetch succeeded
 */
public record FetchResult(int httpStatus, String etag, Instant lastModified, List<RawJob> jobs, String error) {

    /** The site did not answer, so there is no real HTTP status. */
    public static final int NO_RESPONSE = 0;

    public FetchResult {
        jobs = List.copyOf(jobs);
    }

    public static FetchResult success(int httpStatus, String etag, Instant lastModified, List<RawJob> jobs) {
        return new FetchResult(httpStatus, etag, lastModified, jobs, null);
    }

    public static FetchResult failed(int httpStatus, String error) {
        return new FetchResult(httpStatus, null, null, List.of(), error);
    }

    public boolean succeeded() {
        return error == null;
    }
}
