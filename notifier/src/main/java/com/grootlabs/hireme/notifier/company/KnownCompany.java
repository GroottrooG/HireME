package com.grootlabs.hireme.notifier.company;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A company that the crawler knows, read from the crawler's {@code companies} collection. Only the two fields we need;
 * the others are ignored.
 */
@Document("companies")
public record KnownCompany(@Id String domain, String name) {}
