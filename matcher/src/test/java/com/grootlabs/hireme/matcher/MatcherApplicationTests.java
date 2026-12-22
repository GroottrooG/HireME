package com.grootlabs.hireme.matcher;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(MongoTestContainer.class)
class MatcherApplicationTests {

    @Test
    void contextLoads() {}
}
