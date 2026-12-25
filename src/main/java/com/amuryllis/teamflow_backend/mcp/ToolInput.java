package com.amuryllis.teamflow_backend.mcp;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

/** Applies to a tool the limits that the API already declares in its requests. */
@Component
class ToolInput {

  private final Validator validator;

  ToolInput(Validator validator) {
    this.validator = validator;
  }

  <T> T check(T request) {
    var violations = validator.validate(request);
    if (!violations.isEmpty()) {
      throw new ConstraintViolationException(violations);
    }
    return request;
  }
}
