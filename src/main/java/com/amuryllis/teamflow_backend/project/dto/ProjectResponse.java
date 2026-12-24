package com.amuryllis.teamflow_backend.project.dto;

import com.amuryllis.teamflow_backend.project.Project;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public record ProjectResponse(
    @Schema(example = "1") Long id,
    @Schema(example = "1") Long workspaceId,
    @Schema(example = "Checkout platform") String name,
    @Schema(example = "2026-12-01T09:05:00Z") OffsetDateTime createdAt) {

  public static ProjectResponse from(Project project) {
    return new ProjectResponse(
        project.getId(), project.getWorkspace().getId(), project.getName(), project.getCreatedAt());
  }
}
