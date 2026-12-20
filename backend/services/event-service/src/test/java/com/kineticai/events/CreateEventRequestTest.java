package com.kineticai.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

class CreateEventRequestTest {
  private final jakarta.validation.Validator validator =
      Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void rejectsMissingOrEmptyRequiredFields() {
    assertEquals(2, validator.validate(new CreateEventRequest("", null, null)).size());
  }

  @Test
  void allowsOptionalType() {
    assertTrue(validator.validate(new CreateEventRequest("sensor", 1.0, null)).isEmpty());
  }
}
