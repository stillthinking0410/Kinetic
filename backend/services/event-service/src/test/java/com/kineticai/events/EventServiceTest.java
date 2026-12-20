package com.kineticai.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

class EventServiceTest {
  @Test
  void publishesExistingEventShapeBeforeAccepting() throws Exception {
    @SuppressWarnings("unchecked")
    KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    EventRepository repository = mock(EventRepository.class);
    when(kafka.send(anyString(), anyString())).thenReturn(CompletableFuture.completedFuture(null));
    EventService service = new EventService(kafka, repository, "events");

    assertEquals(
        "accepted", service.create(new CreateEventRequest("sensor-1", 42.0, null)).get("status"));

    var message = org.mockito.ArgumentCaptor.forClass(String.class);
    verify(kafka).send(org.mockito.ArgumentMatchers.eq("events"), message.capture());
    var payload = JsonParser.parseString(message.getValue()).getAsJsonObject();
    assertEquals("sensor-1", payload.get("sensorId").getAsString());
    assertEquals(42.0, payload.get("value").getAsDouble());
    assertEquals("", payload.get("type").getAsString());
  }

  @Test
  void doesNotAcceptAnEventWhenKafkaPublishFails() {
    @SuppressWarnings("unchecked")
    KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    when(kafka.send(anyString(), anyString()))
        .thenReturn(
            CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));
    EventService service = new EventService(kafka, mock(EventRepository.class), "events");

    assertThrows(
        ExecutionException.class, () -> service.create(new CreateEventRequest("s", 1.0, "test")));
  }
}
