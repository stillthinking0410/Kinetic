package com.kineticai.api_gateway.websocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.kafka.listener.auto-startup=false")
class AlertWebSocketTest {
  @LocalServerPort int port;

  @Autowired AlertConsumer consumer;

  @Autowired KafkaListenerEndpointRegistry kafkaListeners;

  @MockitoSpyBean AlertWebSocketHandler handler;

  @Test
  void retainsHealthEndpoint() throws Exception {
    assertEquals(1, kafkaListeners.getListenerContainers().size());
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/health")).GET().build();
    HttpResponse<String> response =
        HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(200, response.statusCode());
    assertEquals("API Gateway Running", response.body());
  }

  @Test
  void deliversExistingAlertPayloadToAWebSocketClient() throws Exception {
    CompletableFuture<String> received = new CompletableFuture<>();
    CountDownLatch registered = new CountDownLatch(1);
    doAnswer(
            invocation -> {
              invocation.callRealMethod();
              registered.countDown();
              return null;
            })
        .when(handler)
        .afterConnectionEstablished(any());
    WebSocket socket =
        HttpClient.newHttpClient()
            .newWebSocketBuilder()
            .buildAsync(
                URI.create("ws://localhost:" + port + "/alerts"),
                new WebSocket.Listener() {
                  @Override
                  public void onOpen(WebSocket webSocket) {
                    webSocket.request(1);
                  }

                  @Override
                  public CompletionStage<?> onText(
                      WebSocket webSocket, CharSequence data, boolean last) {
                    received.complete(data.toString());
                    return null;
                  }
                })
            .get(5, TimeUnit.SECONDS);
    try {
      assertTrue(registered.await(5, TimeUnit.SECONDS));
      String alert = "{\"type\":\"LATENCY_ANOMALY\",\"processingTime\":42,\"severity\":\"HIGH\"}";
      consumer.receive(alert);
      assertEquals(alert, received.get(5, TimeUnit.SECONDS));
    } finally {
      socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
    }
  }
}
