package com.kineticai.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"spring.kafka.listener.auto-startup=false", "spring.datasource.password=test"})
class EventHttpTest {
  @LocalServerPort int port;

  @MockitoBean KafkaTemplate<String, String> kafka;

  @MockitoBean EventRepository repository;

  @Autowired KafkaListenerEndpointRegistry kafkaListeners;

  private final HttpClient client = HttpClient.newHttpClient();

  @BeforeEach
  void setUp() {
    when(kafka.send(anyString(), anyString())).thenReturn(CompletableFuture.completedFuture(null));
    when(repository.findRecent(50)).thenReturn(List.of());
  }

  private HttpResponse<String> send(String path, String body) throws Exception {
    var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    var request =
        body == null
            ? builder.GET().build()
            : builder
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
    return client.send(request, HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void servesExistingHttpEndpoints() throws Exception {
    assertEquals(1, kafkaListeners.getListenerContainers().size());
    assertEquals("Kinetic AI Backend", send("/", null).body());
    assertTrue(send("/health", null).body().contains("\"status\":\"ok\""));
    assertEquals("[]", send("/events", null).body());
    var response = send("/events", "{\"sensorId\":\"sensor\",\"value\":1.0}");
    assertEquals(201, response.statusCode());
    assertTrue(response.body().contains("\"status\":\"accepted\""));
    assertEquals(201, send("/events", "{\"sensorId\":\"sensor\",\"value\":42}").statusCode());
  }

  @Test
  void rejectsInvalidEvents() throws Exception {
    assertEquals(400, send("/events", "{\"sensorId\":\"\",\"value\":1.0}").statusCode());
    assertEquals(400, send("/events", "{\"sensorId\":\"sensor\"}").statusCode());
    assertEquals(
        400, send("/events", "{\"sensorId\":\"sensor\",\"value\":\"not-a-number\"}").statusCode());
    assertEquals(400, send("/events", "{\"sensorId\":\"sensor\",\"value\":\"1.0\"}").statusCode());
    assertEquals(400, send("/events", "{\"sensorId\":12,\"value\":1.0}").statusCode());
    assertEquals(
        400, send("/events", "{\"sensorId\":\"sensor\",\"value\":1.0,\"type\":12}").statusCode());
  }
}
