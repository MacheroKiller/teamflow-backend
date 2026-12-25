package com.amuryllis.teamflow_backend.story.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record StoryBatchRequest(
    @Schema(example = "1") @NotNull Long projectId,
    @Schema(example = "14", description = "Null sends them to the backlog") Long sprintId,
    @NotEmpty @Size(max = 20) List<@Valid @NotNull Item> stories) {

  @Schema(name = "StoryBatchItem")
  public record Item(
      @Schema(example = "Offer store credit as a refund option") @NotBlank @Size(max = 200)
          String title,
      @Schema(example = "Customers should see the balance at once.") @Size(max = 5000)
          String description,
      @Schema(example = "3", description = "Null leaves it without anybody") Long assigneeId) {}
}
