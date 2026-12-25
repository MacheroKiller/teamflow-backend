package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.story.Story;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public record StoryResponse(
    @Schema(example = "42") Long id,
    @Schema(example = "1") Long projectId,
    @Schema(example = "3", description = "Null when nobody has it") Long assigneeId,
    @Schema(example = "Retry failed payment webhooks") String title,
    @Schema(example = "Back off for up to 24 hours, then alert the on-call engineer.")
        String description,
    @Schema(example = "IN_PROGRESS") StoryStatus status,
    @Schema(example = "2026-12-15T09:30:00Z") OffsetDateTime createdAt,
    @Schema(example = "2026-12-18T16:12:00Z") OffsetDateTime updatedAt,
    @Schema(example = "12", description = "The number that people see, unique in its project")
        Integer ref,
    @Schema(example = "14", description = "Null while it is in the backlog") Long sprintId,
    @Schema(example = "2", description = "Send it back when editing") long version,
    @Schema(description = "Null unless it is a proposal that waits for a person")
        ProposalResponse proposal,
    @Schema(
            example = "null",
            nullable = true,
            description = "When it was archived. Null while it is not")
        OffsetDateTime archivedAt) {

  public static StoryResponse from(Story story) {
    return new StoryResponse(
        story.getId(),
        story.getProject().getId(),
        story.getAssignee() != null ? story.getAssignee().getId() : null,
        story.getTitle(),
        story.getDescription(),
        story.getStatus(),
        story.getCreatedAt(),
        story.getUpdatedAt(),
        story.getRef(),
        story.getSprint() != null ? story.getSprint().getId() : null,
        story.getVersion(),
        ProposalResponse.from(story),
        story.getArchivedAt());
  }
}
