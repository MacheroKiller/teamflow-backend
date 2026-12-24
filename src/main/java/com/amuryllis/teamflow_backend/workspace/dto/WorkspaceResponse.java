package com.amuryllis.teamflow_backend.workspace.dto;

import com.amuryllis.teamflow_backend.workspace.Workspace;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

public record WorkspaceResponse(
    @Schema(example = "1") Long id,
    @Schema(example = "Northwind") String name,
    @Schema(example = "2026-12-01T09:00:00Z") OffsetDateTime createdAt) {

  public static WorkspaceResponse from(Workspace workspace) {
    return new WorkspaceResponse(workspace.getId(), workspace.getName(), workspace.getCreatedAt());
  }
}
