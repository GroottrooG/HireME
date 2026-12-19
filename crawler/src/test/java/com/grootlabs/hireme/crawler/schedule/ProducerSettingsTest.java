package com.grootlabs.hireme.crawler.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
import java.util.Map;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ProducerFactory;

@SpringBootTest
@Import(MongoTestContainer.class)
class ProducerSettingsTest {

    @Autowired
    private ProducerFactory<?, ?> producers;

    @Test
    void neverLosesOrRepeatsAnEventWhenKafkaRetries() {
        assertThat(setting(ProducerConfig.ACKS_CONFIG)).isEqualTo("all");
        assertThat(setting(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG)).isEqualTo("true");
    }

    @Test
    void compressesEventsAndAllowsBigOnes() {
        assertThat(setting(ProducerConfig.COMPRESSION_TYPE_CONFIG)).isEqualTo("zstd");
        // The biggest board we poll is 8 MB, so leave room for it to grow.
        assertThat(Integer.parseInt(setting(ProducerConfig.MAX_REQUEST_SIZE_CONFIG)))
                .isGreaterThanOrEqualTo(16 * 1024 * 1024);
    }

    @Test
    void givesUpSoonEnoughToPollTheOtherBoards() {
        assertThat(Integer.parseInt(setting(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG)))
                .isLessThanOrEqualTo(30_000);
        assertThat(Integer.parseInt(setting(ProducerConfig.MAX_BLOCK_MS_CONFIG)))
                .isLessThanOrEqualTo(10_000);
    }

    private String setting(String name) {
        Map<String, Object> settings = producers.getConfigurationProperties();
        assertThat(settings).containsKey(name);
        return settings.get(name).toString();
    }
}
