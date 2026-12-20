package com.kineticai.api_gateway.websocket;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class AlertConsumer {
  private final AlertWebSocketHandler handler;

  public AlertConsumer(AlertWebSocketHandler handler) {
    this.handler = handler;
  }

  @KafkaListener(topics = "${ALERTS_TOPIC:alerts}", groupId = "${ALERTS_GROUP_NAME:gateway-alerts}")
  public void receive(String payload) {
    handler.broadcast(payload);
  }
}
