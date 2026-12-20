package com.kineticai.events;

import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class EventController {
  private final EventService service;

  public EventController(EventService service) {
    this.service = service;
  }

  @GetMapping("/")
  public String root() {
    return "Kinetic AI Backend";
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "ok", "time", Instant.now().toString());
  }

  @PostMapping("/events")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, String> create(@Valid @RequestBody CreateEventRequest event)
      throws InterruptedException, ExecutionException {
    return service.create(event);
  }

  @GetMapping("/events")
  public List<EventRecord> recent(@RequestParam(defaultValue = "50") int limit) {
    return service.findRecent(limit);
  }
}
