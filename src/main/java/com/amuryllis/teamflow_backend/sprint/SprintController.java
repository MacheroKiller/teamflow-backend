package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.sprint.dto.SprintReportResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Sprints", description = "How a sprint is going")
@RestController
@RequestMapping("/api/v1/sprints")
public class SprintController {

  private final SprintService sprintService;

  public SprintController(SprintService sprintService) {
    this.sprintService = sprintService;
  }

  @Operation(
      summary = "Get the report of a sprint",
      description =
          "Totals by status and by person, and the stories that are finished and pending.")
  @GetMapping("/{id}/report")
  public SprintReportResponse getSprintReport(@Parameter(example = "14") @PathVariable Long id) {
    return sprintService.report(id);
  }
}
