package com.grootlabs.hireme.crawler;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.crawler.ats.AtsAdapter;
import com.grootlabs.hireme.crawler.ats.client.HttpProperties;
import com.grootlabs.hireme.crawler.company.AtsType;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(MongoTestContainer.class)
class CrawlerApplicationTests {

    @Test
    void registersEveryAdapterUnderItsHiringSystem(@Autowired Map<AtsType, AtsAdapter> adapters) {
        assertThat(adapters).containsOnlyKeys(AtsType.GREENHOUSE, AtsType.LEVER);
        assertThat(adapters)
                .allSatisfy((type, adapter) -> assertThat(adapter.type()).isEqualTo(type));
    }

    @Test
    void limitsHowLongAJobBoardMayTake(@Autowired HttpProperties http) {
        assertThat(http.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(http.requestTimeout()).isEqualTo(Duration.ofSeconds(10));
    }
}
