package com.kineticai.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

class EventProcessorTest {
  @Test
  void savesEventAndPublishesMeasuredProcessingTime() throws Exception {
    EventRepository repository = mock(EventRepository.class);
    @SuppressWarnings("unchecked")
    KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    when(kafka.send(anyString(), anyString())).thenReturn(CompletableFuture.completedFuture(null));
    LongSupplier clock = mock(LongSupplier.class);
    when(clock.getAsLong()).thenReturn(100L, 135L);
    EventProcessor processor =
        new EventProcessor(repository, kafka, "processing-times", clock, () -> {});

    processor.process("{\"sensorId\":\"sensor-1\",\"value\":42.0,\"type\":\"\"}");

    verify(repository).create("sensor-1", 42.0, "");
    var message = org.mockito.ArgumentCaptor.forClass(String.class);
    verify(kafka).send(org.mockito.ArgumentMatchers.eq("processing-times"), message.capture());
    var payload = JsonParser.parseString(message.getValue()).getAsJsonObject();
    assertEquals(35L, payload.get("processingTime").getAsLong());
  }
}
