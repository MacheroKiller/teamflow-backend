package com.amuryllis.teamflow_backend.mcp.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.amuryllis.teamflow_backend.mcp.enums.Place;
import java.time.OffsetDateTime;

/** A whole story. `version` is what update_story asks for. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StoryResult(
    Long id,
    Integer ref,
    Long projectId,
    String title,
    String description,
    Place place,
    Long sprintId,
    Long assigneeId,
    String assignee,
    String proposedBy,
    long version,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    String url) {}
