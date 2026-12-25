package com.amuryllis.teamflow_backend.mcp.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.amuryllis.teamflow_backend.mcp.enums.Place;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChangedStoryResult(
    Long id,
    Integer ref,
    String title,
    Place place,
    Long sprintId,
    Long assigneeId,
    long version,
    String url) {}
