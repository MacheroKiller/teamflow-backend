package com.amuryllis.teamflow_backend.mcp.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.util.List;

/** Without null fields, as every result of a tool: an assistant pays for each word. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjectsResult(
    List<Project> projects, int page, int totalPages, long totalProjects, String boardUrl) {

  @JsonInclude(JsonInclude.Include.NON_EMPTY)
  public record Project(
      Long id,
      String name,
      Sprint activeSprint,
      List<Sprint> plannedSprints,
      List<Member> members) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Sprint(
      Long id, String name, String goal, LocalDate startsOn, LocalDate endsOn) {}

  /** `isYou` marks the person whose token it is. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Member(Long id, String name, Boolean isYou) {}
}
