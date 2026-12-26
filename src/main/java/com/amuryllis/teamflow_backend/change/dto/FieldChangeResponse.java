package com.amuryllis.teamflow_backend.change.dto;

import com.amuryllis.teamflow_backend.change.FieldChange;
import io.swagger.v3.oas.annotations.media.Schema;

public record FieldChangeResponse(
    @Schema(
            example = "assignee",
            description =
                "`title`, `description`, `assignee`, `status` or `sprint`. Of a project or a sprint:"
                    + " `name`, `goal`, `startsOn` or `endsOn`")
        String field,
    @Schema(example = "Maya Chen", description = "Null if it was empty") String from,
    @Schema(example = "Tomás Okafor", description = "Null if it was left empty") String to) {

  static FieldChangeResponse from(FieldChange change) {
    return new FieldChangeResponse(
        change.field(),
        change.fromName() == null ? change.from() : change.fromName(),
        change.toName() == null ? change.to() : change.toName());
  }
}
