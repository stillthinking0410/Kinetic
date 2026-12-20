package com.kineticai.events;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record CreateEventRequest(@NotEmpty String sensorId, @NotNull Double value, String type) {}
