package com.grootlabs.hireme.notifier;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** The application starts with the test settings, and without a real Telegram bot. */
@SpringBootTest
@Import(MongoTestContainer.class)
class NotifierApplicationTests {

    @Test
    void contextLoads() {}
}
