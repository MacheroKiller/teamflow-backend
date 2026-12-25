package com.amuryllis.teamflow_backend.change.dto;

import com.amuryllis.teamflow_backend.change.FieldChange;
import com.amuryllis.teamflow_backend.change.StoryChange;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record ChangeResponse(
    @Schema(example = "318") Long id,
    @Schema(example = "EDITED") ChangeType type,
    @Schema(
            example = "Sprint 15",
            description = "The sprint or the project that changed. Null when it is a story")
        String subject,
    ChangeAuthorResponse author,
    @Schema(example = "2026-12-24T16:12:00Z") OffsetDateTime createdAt,
    List<FieldChangeResponse> fields,
    @Schema(
            example = "6f1c1c1e-0d8e-4a55-9a37-0a7c3b1f7a52",
            description = "Shared by all that one request of a program did. Null from the web")
        UUID batchId,
    @Schema(example = "true", description = "Whether its batch can be undone") boolean canUndo) {

  public static ChangeResponse from(StoryChange change) {
    return new ChangeResponse(
        change.getId(),
        change.getType(),
        change.getSubject(),
        ChangeAuthorResponse.from(change),
        change.getCreatedAt(),
        change.getFields().stream()
            .filter(FieldChange::differs)
            .filter(field -> !field.field().equals(FieldChange.POSITION))
            .map(FieldChangeResponse::from)
            .toList(),
        change.getBatchId(),
        change.getBatchId() != null && change.getUndoneAt() == null);
  }
}
