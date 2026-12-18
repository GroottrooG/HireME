package com.grootlabs.hireme.crawler.company;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A company whose job board we poll.
 *
 * @param domain the company's main website. It is also the document id, so a company exists only once.
 * @param boardSlug the company's name in its hiring system, when the board is found by name
 * @param boardUrl the board's address, when a name is not enough to find it
 * @param tier 1 is most wanted, 3 is least
 */
@Document("companies")
public record Company(
        @Id String domain,
        String name,
        String careersUrl,
        AtsType atsType,
        String boardSlug,
        String boardUrl,
        int tier,
        String notes) {

    public Company {
        requireText(domain, "domain", domain);
        requireText(name, "name", domain);
        requireText(careersUrl, "careersUrl", domain);
        if (atsType == null) {
            throw new IllegalArgumentException(domain + ": atsType is missing");
        }
        if (tier < 1 || tier > 3) {
            throw new IllegalArgumentException(domain + ": tier must be 1, 2 or 3 but is " + tier);
        }
    }

    private static void requireText(String value, String field, String domain) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(domain + ": " + field + " is missing");
        }
    }
}
