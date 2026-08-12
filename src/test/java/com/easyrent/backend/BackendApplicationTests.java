package com.easyrent.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = "holiday.sync.on-startup=false")
class BackendApplicationTests {

  @Test
  void contextLoads() {}
}
