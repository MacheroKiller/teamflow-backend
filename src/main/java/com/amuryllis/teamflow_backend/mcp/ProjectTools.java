package com.amuryllis.teamflow_backend.mcp;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.mcp.dto.ProjectsResult;
import com.amuryllis.teamflow_backend.mcp.dto.SprintReportResult;
import com.amuryllis.teamflow_backend.page.PageQuery;
import com.amuryllis.teamflow_backend.project.ProjectService;
import com.amuryllis.teamflow_backend.project.dto.ProjectOverviewResponse;
import com.amuryllis.teamflow_backend.sprint.SprintService;
import com.amuryllis.teamflow_backend.sprint.dto.SprintReportResponse.ReportStory;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** What an assistant can learn about projects and sprints. */
@Component
class ProjectTools {

  /** The description of sprint_report says it too. */
  private static final int REPORT_STORIES = 20;

  private final ProjectService projectService;
  private final SprintService sprintService;
  private final CurrentUser currentUser;
  private final ToolInput input;
  private final WebLinks links;

  ProjectTools(
      ProjectService projectService,
      SprintService sprintService,
      CurrentUser currentUser,
      ToolInput input,
      WebLinks links) {
    this.projectService = projectService;
    this.sprintService = sprintService;
    this.currentUser = currentUser;
    this.input = input;
    this.links = links;
  }

  @McpTool(
      name = "list_projects",
      title = "List projects",
      description =
          """
          Lists the projects that you can see, each with its active sprint, its planned sprints and \
          its members. Use it first in every conversation: the other tools need the ids that it \
          gives, and an id must never be guessed. The member with isYou is the person you work for, \
          so "me" and "my stories" are theirs. The board shows activeSprint. plannedSprints have not \
          started: their stories wait there until a person starts them. A project without any of \
          them only has a backlog.""",
      annotations =
          @McpAnnotations(
              title = "List projects",
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public ProjectsResult listProjects(
      @McpToolParam(required = false, description = "Which page. The first one is 1.")
          Integer page) {
    var found = projectService.overview(input.check(new PageQuery(page, null)).pageable());
    return new ProjectsResult(
        found.getContent().stream().map(this::project).toList(),
        found.getNumber() + 1,
        found.getTotalPages(),
        found.getTotalElements(),
        links.board());
  }

  @McpTool(
      name = "sprint_report",
      title = "Report of a sprint",
      description =
          """
          Tells how a sprint is going: how many stories are to do, in progress and done, in total \
          and for each person, and which ones are pending and done. Use it for a summary of the \
          sprint, a daily update or "how are we doing", instead of counting stories yourself. \
          Proposals and archived stories do not count. Of a planned sprint, it tells what is ready \
          to start. Of a closed one, pending is what it left unfinished, as it was then: those \
          stories went on somewhere else. Each list brings 20 stories at most; \
          morePending and moreDone say how many are missing, and list_stories gives them.""",
      annotations =
          @McpAnnotations(
              title = "Report of a sprint",
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public SprintReportResult sprintReport(
      @McpToolParam(description = "The id of the sprint, from list_projects.") Long sprintId) {
    var report = sprintService.report(sprintId);
    SprintResponse sprint = report.sprint();
    return new SprintReportResult(
        report.project().name(),
        new SprintReportResult.Sprint(
            sprint.id(),
            sprint.name(),
            sprint.goal(),
            sprint.startsOn(),
            sprint.endsOn(),
            sprint.status()),
        report.totals(),
        report.byAssignee().stream()
            .map(
                group ->
                    group.assignee() == null
                        ? new SprintReportResult.ByAssignee(null, null, group.totals())
                        : new SprintReportResult.ByAssignee(
                            group.assignee().id(),
                            group.assignee().displayName(),
                            group.totals()))
            .toList(),
        first(report.pending()),
        rest(report.pending()),
        first(report.done()),
        rest(report.done()),
        links.board());
  }

  private ProjectsResult.Project project(ProjectOverviewResponse found) {
    return new ProjectsResult.Project(
        found.project().id(),
        found.project().name(),
        sprints(found, SprintStatus.ACTIVE).findFirst().orElse(null),
        sprints(found, SprintStatus.PLANNED).toList(),
        found.members().stream()
            .map(
                member ->
                    new ProjectsResult.Member(
                        member.id(),
                        member.displayName(),
                        member.username().equals(currentUser.username()) ? true : null))
            .toList());
  }

  private static Stream<ProjectsResult.Sprint> sprints(
      ProjectOverviewResponse found, SprintStatus status) {
    return found.openSprints().stream()
        .filter(sprint -> sprint.status() == status)
        .map(
            sprint ->
                new ProjectsResult.Sprint(
                    sprint.id(), sprint.name(), sprint.goal(), sprint.startsOn(), sprint.endsOn()));
  }

  private List<SprintReportResult.Item> first(List<ReportStory> stories) {
    return stories.stream()
        .limit(REPORT_STORIES)
        .map(
            story ->
                new SprintReportResult.Item(
                    story.id(),
                    story.ref(),
                    story.title(),
                    story.status(),
                    story.assigneeId(),
                    links.story(story.id())))
        .toList();
  }

  private static int rest(List<ReportStory> stories) {
    return Math.max(0, stories.size() - REPORT_STORIES);
  }
}
