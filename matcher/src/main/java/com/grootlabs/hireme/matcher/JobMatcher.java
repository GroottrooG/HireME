package com.grootlabs.hireme.matcher;

import com.grootlabs.hireme.schemas.JobEvent;
import java.util.List;

/** Decides whether a job fits a user's filters. Pure code: no MongoDB, no Kafka. */
final class JobMatcher {

    private JobMatcher() {}

    /**
     * All three filters must fit, but within one filter a single value is enough: (java OR kotlin) AND (pune OR remote)
     * AND (groww.in). An empty filter fits everything.
     */
    static boolean matches(Subscription subscription, JobEvent job) {
        // 1. Cheapest: is the company in the list?
        List<String> companies = subscription.companies();
        if (companies != null && !companies.isEmpty() && !companies.contains(job.getCompanyId())) {
            return false;
        }

        // 2. Second cheapest: keywords against a single title string
        List<String> keywords = subscription.keywords();
        if (keywords != null && !keywords.isEmpty()) {
            boolean keywordMatched = keywords.stream().anyMatch(kw -> TextMatch.containsWord(job.getTitle(), kw));
            if (!keywordMatched) {
                return false;
            }
        }

        // 3. Most expensive: nested loop over job locations x location filters
        List<String> locations = subscription.locations();
        if (locations != null && !locations.isEmpty()) {
            List<String> jobLocations = job.getLocations();
            if (jobLocations == null || jobLocations.isEmpty()) {
                return false;
            }
            boolean locationMatched = jobLocations.stream().anyMatch(jobLoc -> locations.stream()
                    .anyMatch(filterLoc -> TextMatch.containsWord(jobLoc, filterLoc)));
            if (!locationMatched) {
                return false;
            }
        }

        return true;
    }
}
