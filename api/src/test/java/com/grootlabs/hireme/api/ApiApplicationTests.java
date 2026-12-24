package com.grootlabs.hireme.api;

import com.grootlabs.hireme.testsupport.MongoTestContainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(MongoTestContainer.class)
class ApiApplicationTests {

    @Test
    void contextLoads() {}
}
