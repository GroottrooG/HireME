package com.grootlabs.hireme.crawler.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.crawler.company.AtsType;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@SpringBootTest
@Import(MongoTestContainer.class)
class BoardLoaderTest {

    private static final Query GROWW = Query.query(Criteria.where("_id").is("groww.in"));

    @Autowired
    private BoardLoader loader;

    @Autowired
    private MongoTemplate mongo;

    /** One board per company that CompanyLoader stored at start-up. */
    private int companyCount() {
        return (int) mongo.count(new Query(), "companies");
    }

    @BeforeEach
    void startWithoutBoards() {
        mongo.remove(new Query(), ScheduledBoard.class);
    }

    @Test
    void createsOneBoardPerCompany() {
        loader.run(null);

        assertThat(mongo.findAll(ScheduledBoard.class)).hasSize(companyCount());
        ScheduledBoard groww = mongo.findOne(GROWW, ScheduledBoard.class);
        assertThat(groww).isNotNull();
        assertThat(groww.companyId()).isEqualTo("groww.in");
        assertThat(groww.adapter()).isEqualTo(AtsType.GREENHOUSE);
        assertThat(groww.slug()).isEqualTo("groww");
        assertThat(groww.pollIntervalSec()).isEqualTo(600);
        assertThat(groww.nextPollAt()).isBeforeOrEqualTo(Instant.now());
        assertThat(groww.lastPolledAt()).isNull();
        assertThat(groww.health()).isEqualTo(BoardHealth.OK);
    }

    @Test
    void keepsTheAddressOfABoardWithoutASlug() {
        loader.run(null);

        ScheduledBoard postman = mongo.findById("postman.com", ScheduledBoard.class);
        assertThat(postman.slug()).isNull();
        assertThat(postman.boardUrl()).isEqualTo("https://postman.wd108.myworkdayjobs.com/careers");
    }

    @Test
    void loadingAgainKeepsTheScheduleButFollowsTheCompanyList() {
        loader.run(null);
        Instant nextPollAt = Instant.parse("2030-01-01T00:00:00Z");
        mongo.updateFirst(
                GROWW,
                new Update()
                        .set("nextPollAt", nextPollAt)
                        .set("health", BoardHealth.FAILING)
                        .set("slug", "old-slug"),
                ScheduledBoard.class);

        loader.run(null);

        assertThat(mongo.findAll(ScheduledBoard.class)).hasSize(companyCount());
        ScheduledBoard groww = mongo.findOne(GROWW, ScheduledBoard.class);
        assertThat(groww.nextPollAt()).isEqualTo(nextPollAt);
        assertThat(groww.health()).isEqualTo(BoardHealth.FAILING);
        assertThat(groww.slug()).isEqualTo("groww");
    }

    @Test
    void indexesNextPollAt() {
        loader.run(null);

        assertThat(mongo.indexOps(ScheduledBoard.class).getIndexInfo())
                .anySatisfy(index -> assertThat(index.isIndexForFields(List.of("nextPollAt")))
                        .isTrue());
    }
}
