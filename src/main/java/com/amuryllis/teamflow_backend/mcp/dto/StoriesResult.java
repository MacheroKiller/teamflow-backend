package com.amuryllis.teamflow_backend.mcp.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.amuryllis.teamflow_backend.mcp.enums.Place;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record StoriesResult(
    List<Item> stories,
    int page,
    int totalPages,
    long totalStories,
    /* The proposals that the same filters find, which the list leaves out. */
    Long matchingProposals) {

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Item(
      Long id,
      Integer ref,
      String title,
      String excerpt,
      Place place,
      Long sprintId,
      Long assigneeId,
      String proposedBy,
      String url) {}
}
