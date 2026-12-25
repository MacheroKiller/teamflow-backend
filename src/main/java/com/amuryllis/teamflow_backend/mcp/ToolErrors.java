package com.amuryllis.teamflow_backend.mcp;

import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.error.ForbiddenException;
import com.amuryllis.teamflow_backend.error.InvalidRequestException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import jakarta.validation.ConstraintViolationException;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;

/** Tells an assistant what went wrong and how to go on. What is not expected is only logged. */
@Component
class ToolErrors {

  private static final Logger log = LoggerFactory.getLogger(ToolErrors.class);

  String explain(String tool, Exception failure) {
    return switch (failure) {
      case NotFoundException missing ->
          missing.getMessage()
              + ", was archived, or you cannot see it. Get the right id with list_projects or"
              + " list_stories.";
      case ConstraintViolationException invalid ->
          "Nothing was changed. Correct these values and try again: "
              + invalid.getConstraintViolations().stream()
                  .map(value -> value.getPropertyPath() + " " + value.getMessage())
                  .sorted()
                  .collect(Collectors.joining("; "));
      case InvalidRequestException invalid ->
          "Nothing was changed. Correct this value and try again: %s %s"
              .formatted(invalid.field(), invalid.getMessage());
      case ObjectOptimisticLockingFailureException changed ->
          "Nothing was changed: somebody else edited the story after you read it. Read it again with"
              + " get_story, keep what they wrote, and try again with the new version.";
      case ConflictException conflict -> conflict.getMessage();
      case ForbiddenException forbidden -> forbidden.getMessage();
      case JacksonException wrongType ->
          "Nothing was changed: a value has the wrong type. Check what " + tool + " accepts.";
      default -> {
        log.error("The tool {} failed", tool, failure);
        yield "Something failed in TeamFlow. Try again in a minute, and tell the person if it goes"
            + " on.";
      }
    };
  }
}
