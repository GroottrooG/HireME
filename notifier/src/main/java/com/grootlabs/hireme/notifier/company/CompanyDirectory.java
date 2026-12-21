package com.grootlabs.hireme.notifier.company;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/**
 * The companies a user can choose from. The crawler fills {@code companies}; we only read it. About 50 companies, so
 * reading all of them for each lookup is fine.
 */
@Component
@RequiredArgsConstructor
public class CompanyDirectory {

    private final MongoTemplate mongo;

    /** Sorted by name, for showing to the user. */
    public List<KnownCompany> all() {
        return mongo.findAll(KnownCompany.class).stream()
                .sorted(Comparator.comparing(company -> company.name().toLowerCase()))
                .toList();
    }

    /** By name or domain, ignoring case: "Groww", "groww" and "groww.in" all find Groww. */
    public Optional<KnownCompany> find(String nameOrDomain) {
        return mongo.findAll(KnownCompany.class).stream()
                .filter(company -> company.domain().equalsIgnoreCase(nameOrDomain)
                        || company.name().equalsIgnoreCase(nameOrDomain))
                .findFirst();
    }
}
