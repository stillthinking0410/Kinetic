package com.kineticai.events;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class EventProcessor {
  @FunctionalInterface
  interface Delay {
    void apply() throws InterruptedException;
  }

  private final EventRepository repository;
  private final KafkaTemplate<String, String> kafka;
  private final String processingTopic;
  private final LongSupplier clock;
  private final Delay delay;
  private final Gson gson = new Gson();

  @Autowired
  public EventProcessor(
      EventRepository repository,
      KafkaTemplate<String, String> kafka,
      @Value("${app.kafka.processing-topic:processing-times}") String processingTopic,
      @Value("${app.simulation.enabled:false}") boolean simulationEnabled,
      @Value("${app.simulation.normal-delay-ms:0}") long normalDelay,
      @Value("${app.simulation.spike-delay-ms:0}") long spikeDelay) {
    this(
        repository,
        kafka,
        processingTopic,
        System::currentTimeMillis,
        () -> {
          if (simulationEnabled) {
            Thread.sleep(ThreadLocalRandom.current().nextDouble() < 0.2 ? spikeDelay : normalDelay);
          }
        });
  }

  EventProcessor(
      EventRepository repository,
      KafkaTemplate<String, String> kafka,
      String processingTopic,
      LongSupplier clock,
      Delay delay) {
    this.repository = repository;
    this.kafka = kafka;
    this.processingTopic = processingTopic;
    this.clock = clock;
    this.delay = delay;
  }

  @KafkaListener(
      topics = "${app.kafka.events-topic:events}",
      groupId = "${app.kafka.worker-group:events-worker}")
  public void process(String payload) throws InterruptedException, ExecutionException {
    JsonObject event = JsonParser.parseString(payload).getAsJsonObject();
    String sensorId = event.get("sensorId").getAsString();
    double value = event.get("value").getAsDouble();
    String type = event.get("type").getAsString();
    long start = clock.getAsLong();
    try {
      delay.apply();
      repository.create(sensorId, value, type);
      long processingTime = clock.getAsLong() - start;
      kafka.send(processingTopic, gson.toJson(Map.of("processingTime", processingTime))).get();
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw exception;
    }
  }
}
