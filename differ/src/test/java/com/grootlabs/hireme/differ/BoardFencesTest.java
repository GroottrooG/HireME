package com.grootlabs.hireme.differ;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.differ.BoardFences.Fence;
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
class BoardFencesTest {

    @Autowired
    private BoardFences fences;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void startWithoutFences() {
        mongo.remove(new Query(), Fence.class);
    }

    @Test
    void aHigherTokenIsLetThroughAndRemembered() {
        assertThat(fences.letsThrough("acme", 1)).isTrue();
        assertThat(fences.letsThrough("acme", 5)).isTrue();

        assertThat(mongo.findAll(Fence.class)).containsExactly(new Fence("acme", 5));
    }

    @Test
    void aLowerTokenIsStoppedAndChangesNothing() {
        fences.letsThrough("acme", 5);

        assertThat(fences.letsThrough("acme", 4)).isFalse();

        assertThat(mongo.findAll(Fence.class)).containsExactly(new Fence("acme", 5));
    }

    @Test
    void theSameTokenIsLetThroughAgain() {
        fences.letsThrough("acme", 5);

        assertThat(fences.letsThrough("acme", 5)).isTrue();
    }

    @Test
    void boardsDoNotShareAToken() {
        fences.letsThrough("acme", 5);

        assertThat(fences.letsThrough("other", 1)).isTrue();
    }

    @Test
    void eventsFromBeforeLeasesHaveTokenZeroAndAreLetThroughUntilTheFirstRealToken() {
        assertThat(fences.letsThrough("acme", 0)).isTrue();
        assertThat(fences.letsThrough("acme", 0)).isTrue();

        fences.letsThrough("acme", 1);

        assertThat(fences.letsThrough("acme", 0)).isFalse();
    }
}
