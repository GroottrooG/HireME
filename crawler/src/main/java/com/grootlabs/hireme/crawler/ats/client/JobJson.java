package com.grootlabs.hireme.crawler.ats.client;

import java.util.List;
import java.util.function.Function;
import tools.jackson.databind.JsonNode;

/** Reads job JSON strictly, so a changed API shows up as a failure and not as empty or half-filled jobs. */
public final class JobJson {

    private JobJson() {}

    public static <T> List<T> mapArray(JsonNode array, Function<JsonNode, T> mapper) {
        if (!array.isArray()) {
            throw new IllegalArgumentException("expected a list of jobs but found " + array.getNodeType());
        }
        return array.valueStream().map(mapper).toList();
    }

    public static String requiredText(JsonNode job, String field) {
        String text = job.path(field).asString("");
        if (text.isBlank()) {
            throw new IllegalArgumentException("a job has no " + field);
        }
        return text;
    }
}
