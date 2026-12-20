package com.grootlabs.hireme.differ;

import static com.grootlabs.hireme.differ.Polls.MONDAY;
import static com.grootlabs.hireme.differ.Polls.TUESDAY;
import static com.grootlabs.hireme.differ.Polls.openJob;
import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.testsupport.KafkaTestContainer;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

@SpringBootTest
@Import({MongoTestContainer.class, KafkaTestContainer.class})
class JobStoreTest {

    private static final Job JOB_1 = openJob("acme", "1", MONDAY);
    private static final Job JOB_2 = openJob("acme", "2", MONDAY);
    private static final Job OTHER_BOARD = openJob("other", "1", MONDAY);

    @Autowired
    private JobStore store;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void startWithoutJobs() {
        mongo.remove(new Query(), Job.class);
    }

    @Test
    void findsOnlyTheJobsOfTheBoard() {
        mongo.insertAll(List.of(JOB_1, JOB_2.close(), OTHER_BOARD));

        assertThat(store.findByBoard("acme")).containsExactlyInAnyOrder(JOB_1, JOB_2.close());
    }

    @Test
    void savesNewJobs() {
        store.save(new JobChanges(List.of(JOB_1, JOB_2), List.of()));

        assertThat(mongo.findAll(Job.class)).containsExactlyInAnyOrder(JOB_1, JOB_2);
    }

    @Test
    void savingAJobAgainCreatesNoDuplicateAndKeepsFirstSeenAt() {
        store.save(new JobChanges(List.of(JOB_1), List.of()));

        store.save(new JobChanges(List.of(openJob("acme", "1", TUESDAY)), List.of()));

        assertThat(mongo.findAll(Job.class)).containsExactly(JOB_1);
    }

    @Test
    void closesOnlyTheJobThatIsGone() {
        mongo.insertAll(List.of(JOB_1, JOB_2));

        store.save(new JobChanges(List.of(), List.of(JOB_1.close())));

        assertThat(mongo.findAll(Job.class)).containsExactlyInAnyOrder(JOB_1.close(), JOB_2);
    }

    @Test
    void reopensAClosedJob() {
        mongo.insert(JOB_1.close());

        store.save(new JobChanges(List.of(JOB_1), List.of()));

        assertThat(mongo.findAll(Job.class)).containsExactly(JOB_1);
    }

    @Test
    void acceptsAPollThatChangedNothing() {
        store.save(new JobChanges(List.of(), List.of()));

        assertThat(mongo.findAll(Job.class)).isEmpty();
    }

    @Test
    void hasAnIndexOnBoardId() {
        assertThat(mongo.indexOps(Job.class).getIndexInfo())
                .anySatisfy(index ->
                        assertThat(index.isIndexForFields(List.of("boardId"))).isTrue());
    }
}
