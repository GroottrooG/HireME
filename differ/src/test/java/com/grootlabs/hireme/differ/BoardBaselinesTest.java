package com.grootlabs.hireme.differ;

import static com.grootlabs.hireme.differ.Polls.MONDAY;
import static com.grootlabs.hireme.differ.Polls.TUESDAY;
import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.differ.BoardBaselines.Baseline;
import com.grootlabs.hireme.testsupport.KafkaTestContainer;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

@SpringBootTest
@Import({MongoTestContainer.class, KafkaTestContainer.class})
class BoardBaselinesTest {

    @Autowired
    private BoardBaselines baselines;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void startWithoutBaselines() {
        mongo.remove(new Query(), Baseline.class);
    }

    @Test
    void aBoardHasNoBaselineUntilItIsMarked() {
        assertThat(baselines.isTaken("acme")).isFalse();

        baselines.markTaken("acme", MONDAY);

        assertThat(baselines.isTaken("acme")).isTrue();
        assertThat(baselines.isTaken("other")).isFalse();
    }

    @Test
    void markingAgainKeepsTheTimeOfTheFirstPoll() {
        baselines.markTaken("acme", MONDAY);

        baselines.markTaken("acme", TUESDAY);

        assertThat(mongo.findAll(Baseline.class)).containsExactly(new Baseline("acme", MONDAY));
    }
}
