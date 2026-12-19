package com.grootlabs.hireme.crawler.company;

import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.mongodb.core.BulkOperations.BulkMode;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Copies the checked-in company list into MongoDB at start-up. Running it again updates the same documents.
 * A company removed from the file stays in MongoDB.
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
class CompanyLoader implements ApplicationRunner {

    private final CompanyFile companyFile;
    private final MongoTemplate mongo;

    @Override
    public void run(ApplicationArguments args) throws IOException {
        load(companyFile.read(new ClassPathResource("companies.yaml")));
    }

    void load(List<Company> companies) {
        var bulk = mongo.bulkOps(BulkMode.UNORDERED, Company.class);
        for (Company company : companies) {
            // Set only these fields, so anything else stored on the company later is kept.
            var update = new Update()
                    .set("name", company.name())
                    .set("careersUrl", company.careersUrl())
                    .set("atsType", company.atsType())
                    .set("boardSlug", company.boardSlug())
                    .set("boardUrl", company.boardUrl())
                    .set("tier", company.tier())
                    .set("notes", company.notes());
            bulk.upsert(Query.query(Criteria.where("_id").is(company.domain())), update);
        }
        var result = bulk.execute();
        log.info(
                "Companies: {} in the file, {} added, {} changed",
                companies.size(),
                result.getUpserts().size(),
                result.getModifiedCount());
    }
}
