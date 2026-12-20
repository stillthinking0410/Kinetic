package com.kineticai.events;

import com.google.gson.Gson;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class EventService {
  private final KafkaTemplate<String, String> kafka;
  private final EventRepository repository;
  private final String eventsTopic;
  private final Gson gson = new Gson();

  public EventService(
      KafkaTemplate<String, String> kafka,
      EventRepository repository,
      @Value("${app.kafka.events-topic:events}") String eventsTopic) {
    this.kafka = kafka;
    this.repository = repository;
    this.eventsTopic = eventsTopic;
  }

  public Map<String, String> create(CreateEventRequest event)
      throws InterruptedException, ExecutionException {
    String payload =
        gson.toJson(
            Map.of(
                "sensorId", event.sensorId(),
                "value", event.value(),
                "type", event.type() == null ? "" : event.type(),
                "timestamp", Instant.now().toString()));
    try {
      kafka.send(eventsTopic, payload).get();
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw exception;
    }
    return Map.of("status", "accepted");
  }

  public List<EventRecord> findRecent(int limit) {
    return repository.findRecent(limit);
  }
}
