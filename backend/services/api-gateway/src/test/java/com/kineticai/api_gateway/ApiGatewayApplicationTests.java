package com.kineticai.api_gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
class ApiGatewayApplicationTests {

  @Test
  void contextLoads() {}
}
