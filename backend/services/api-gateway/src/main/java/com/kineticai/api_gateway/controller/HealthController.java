package com.kineticai.api_gateway.controller;

import com.kineticai.api_gateway.service.HealthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

  private final HealthService healthService;

  public HealthController(HealthService healthService) {
    this.healthService = healthService;
  }

  @GetMapping("/health")
  public String health() {
    return healthService.getStatus();
  }
}
