package com.grootlabs.hireme.differ;

import com.grootlabs.hireme.testsupport.KafkaTestContainer;
import com.grootlabs.hireme.testsupport.MongoTestContainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import({MongoTestContainer.class, KafkaTestContainer.class})
class DifferApplicationTests {

    @Test
    void contextLoads() {}
}
