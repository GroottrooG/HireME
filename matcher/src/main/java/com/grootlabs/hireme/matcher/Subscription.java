package com.grootlabs.hireme.matcher;

import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Which jobs a user wants to hear about. The notifier writes these; we only read them. An empty list means no filter
 * on that field: any value matches.
 *
 * @param keywords words to look for in the job title, lower case
 * @param locations where the user wants to work, lower case
 * @param companies company domains, the same ids that jobs carry as companyId
 * @param active false after /stop
 */
@Document("subscriptions")
record Subscription(
        @Id String userId, List<String> keywords, List<String> locations, List<String> companies, boolean active) {}
