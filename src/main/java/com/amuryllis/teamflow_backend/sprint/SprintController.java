package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.board.BoardService;
import com.amuryllis.teamflow_backend.board.dto.BoardResponse;
import com.amuryllis.teamflow_backend.page.PageQuery;
import com.amuryllis.teamflow_backend.page.PageResponse;
import com.amuryllis.teamflow_backend.sprint.dto.FinishSprintRequest;
import com.amuryllis.teamflow_backend.sprint.dto.SprintReportResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintRequest;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.function.Function;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Sprints",
    description =
        "Planned, active and closed. Only a person changes them, from the web: a personal token can"
            + " only read them")
@RestController
@RequestMapping("/api/v1")
public class SprintController {

  private final SprintService sprintService;
  private final BoardService boardService;

  public SprintController(SprintService sprintService, BoardService boardService) {
    this.sprintService = sprintService;
    this.boardService = boardService;
  }

  @Operation(summary = "List the sprints of a project", description = "The newest first.")
  @GetMapping("/projects/{id}/sprints")
  public PageResponse<SprintSummaryResponse> listSprints(
      @Parameter(example = "1") @PathVariable Long id, @Valid @ParameterObject PageQuery page) {
    return PageResponse.of(sprintService.list(id, page.pageable()), Function.identity());
  }

  @Operation(
      summary = "Create a sprint",
      description = "It is planned until somebody starts it, and can already get stories.")
  @PostMapping("/projects/{id}/sprints")
  @ResponseStatus(HttpStatus.CREATED)
  public SprintResponse createSprint(
      @Parameter(example = "1") @PathVariable Long id, @Valid @RequestBody SprintRequest request) {
    return SprintResponse.from(sprintService.create(id, request));
  }

  @Operation(
      summary = "Edit a sprint",
      description = "Replaces the name, the goal and the dates. Not of a closed one.")
  @PutMapping("/sprints/{id}")
  public SprintResponse editSprint(
      @Parameter(example = "14") @PathVariable Long id,
      @Valid @RequestBody SprintRequest request) {
    return SprintResponse.from(sprintService.edit(id, request));
  }

  @Operation(
      summary = "Start a planned sprint",
      description = "It becomes the board. A project has one active sprint at most.")
  @PostMapping("/sprints/{id}/start")
  public SprintResponse startSprint(@Parameter(example = "15") @PathVariable Long id) {
    return SprintResponse.from(sprintService.start(id));
  }

  @Operation(
      summary = "Finish the active sprint",
      description =
          "The stories that are done stay in it, and from then on nothing of it changes. The rest"
              + " goes to a planned sprint or to the backlog.")
  @PostMapping("/sprints/{id}/finish")
  public SprintResponse finishSprint(
      @Parameter(example = "14") @PathVariable Long id,
      @Valid @RequestBody FinishSprintRequest request) {
    return SprintResponse.from(sprintService.finish(id, request));
  }

  @Operation(
      summary = "Delete a planned sprint",
      description = "Its stories go back to the backlog.")
  @DeleteMapping("/sprints/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteSprint(@Parameter(example = "15") @PathVariable Long id) {
    sprintService.delete(id);
  }

  @Operation(
      summary = "Get the stories of a sprint",
      description =
          "In order, and with the same data as the board: `sprint` is the active one, not this"
              + " one.")
  @GetMapping("/sprints/{id}/stories")
  public BoardResponse getSprintStories(@Parameter(example = "15") @PathVariable Long id) {
    return boardService.getSprint(id);
  }

  @Operation(
      summary = "Get the report of a sprint",
      description =
          "Totals by status and by person, and the stories that are finished and pending.")
  @GetMapping("/sprints/{id}/report")
  public SprintReportResponse getSprintReport(@Parameter(example = "14") @PathVariable Long id) {
    return sprintService.report(id);
  }
}
