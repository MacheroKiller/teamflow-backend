package com.amuryllis.teamflow_backend.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;

/** The only shape of an error in the whole API. `fields` appears when the input is wrong. */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(
    @Schema(example = "404") int status,
    @Schema(example = "not_found", description = "The same for every error of this kind")
        String code,
    @Schema(example = "Story 42 does not exist") String message,
    List<Field> fields) {

  public record Field(
      @Schema(example = "title") String field,
      @Schema(example = "must not be blank") String message) {}

  public static ApiError of(HttpStatus status, String message) {
    return of(status, message, List.of());
  }

  public static ApiError of(HttpStatus status, String message, List<Field> fields) {
    return new ApiError(
        status.value(), status.name().toLowerCase(Locale.ROOT), message, List.copyOf(fields));
  }
}
