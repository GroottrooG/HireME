package com.grootlabs.hireme.crawler.schedule;

import com.grootlabs.hireme.crawler.company.Company;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.BulkOperations.BulkMode;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Creates one board per company at start-up. Running it again keeps each board's schedule.
 * Runs after CompanyLoader, which stores the companies that this reads.
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
class BoardLoader implements ApplicationRunner {

    private static final int POLL_INTERVAL_SEC = 600;

    private final MongoTemplate mongo;

    @Override
    public void run(ApplicationArguments args) {
        createIndex();
        loadBoards();
    }

    private void createIndex() {
        mongo.indexOps(ScheduledBoard.class).createIndex(new Index("nextPollAt", Sort.Direction.ASC));
    }

    private void loadBoards() {
        List<Company> companies = mongo.findAll(Company.class);
        var bulk = mongo.bulkOps(BulkMode.UNORDERED, ScheduledBoard.class);
        for (Company company : companies) {
            var update = new Update()
                    .set("companyId", company.domain())
                    .set("adapter", company.atsType())
                    .set("slug", company.boardSlug())
                    .set("boardUrl", company.boardUrl())
                    // Only for a new board, so a restart does not reset the schedule.
                    .setOnInsert("pollIntervalSec", POLL_INTERVAL_SEC)
                    .setOnInsert("nextPollAt", Instant.now())
                    .setOnInsert("health", BoardHealth.OK);
            bulk.upsert(Query.query(Criteria.where("_id").is(company.domain())), update);
        }
        var result = bulk.execute();
        log.info(
                "Boards: {} companies, {} added, {} changed",
                companies.size(),
                result.getUpserts().size(),
                result.getModifiedCount());
    }
}
