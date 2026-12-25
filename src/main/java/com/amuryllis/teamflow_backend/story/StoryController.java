package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.change.dto.ChangeResponse;
import com.amuryllis.teamflow_backend.page.PageQuery;
import com.amuryllis.teamflow_backend.page.PageResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryAssignRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryBatchRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryBatchResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryDetailResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryEditRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryMoveRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryPlaceRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryQuery;
import com.amuryllis.teamflow_backend.story.dto.StoryRequest;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryStatusUpdateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.function.Function;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Stories", description = "Search, create, edit, move, archive and restore")
@RestController
@RequestMapping("/api/v1/stories")
public class StoryController {

  private final StoryService storyService;

  public StoryController(StoryService storyService) {
    this.storyService = storyService;
  }

  @Operation(
      summary = "Search stories",
      description = "Every filter is optional, and they add up. The newest come first.")
  @GetMapping
  public PageResponse<StoryResponse> searchStories(
      @Valid @ParameterObject StoryQuery filters, @Valid @ParameterObject PageQuery page) {
    return PageResponse.of(storyService.search(filters, page), StoryResponse::from);
  }

  @Operation(
      summary = "Get a story",
      description = "With its project, the active sprint and the people it can be assigned to.")
  @GetMapping("/{id}")
  public StoryDetailResponse getStory(@Parameter(example = "42") @PathVariable Long id) {
    return storyService.detail(id);
  }

  @Operation(
      summary = "Create a story",
      description =
          "It goes last in Todo, or in the backlog. When the token is of an assistant, it waits as a"
              + " proposal.")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public StoryResponse createStory(@Valid @RequestBody StoryRequest request) {
    return StoryResponse.from(storyService.create(request));
  }

  @Operation(
      summary = "Create several stories",
      description =
          "Up to 20, all of them or none, in the order they come. When the token is of an assistant,"
              + " they wait as proposals.")
  @PostMapping("/batch")
  @ResponseStatus(HttpStatus.CREATED)
  public StoryBatchResponse createStories(@Valid @RequestBody StoryBatchRequest request) {
    return storyService.createAll(request);
  }

  @Operation(summary = "See who changed a story", description = "The newest changes come first.")
  @GetMapping("/{id}/history")
  public PageResponse<ChangeResponse> getStoryHistory(
      @Parameter(example = "42") @PathVariable Long id, @Valid @ParameterObject PageQuery page) {
    return PageResponse.of(storyService.history(id, page), Function.identity());
  }

  @Operation(
      summary = "Edit a story",
      description =
          "Replaces the title, the description and the assignee. If somebody else changed the story"
              + " after it was read, it answers 409 and changes nothing.")
  @PutMapping("/{id}")
  public StoryResponse editStory(
      @Parameter(example = "42") @PathVariable Long id,
      @Valid @RequestBody StoryEditRequest request) {
    return StoryResponse.from(storyService.edit(id, request));
  }

  @Operation(
      summary = "Change the status",
      description =
          "The story goes last in its new column. Starting one of the backlog brings it to the"
              + " active sprint.")
  @PatchMapping("/{id}/status")
  public StoryResponse changeStoryStatus(
      @Parameter(example = "42") @PathVariable Long id,
      @Valid @RequestBody StoryStatusUpdateRequest request) {
    return StoryResponse.from(storyService.updateStatus(id, request.status()));
  }

  @Operation(summary = "Change the assignee")
  @PatchMapping("/{id}/assignee")
  public StoryResponse assignStory(
      @Parameter(example = "42") @PathVariable Long id, @RequestBody StoryAssignRequest request) {
    return StoryResponse.from(storyService.assign(id, request.assigneeId()));
  }

  @Operation(summary = "Move a story to an exact place of a column")
  @PatchMapping("/{id}/position")
  public StoryResponse moveStory(
      @Parameter(example = "42") @PathVariable Long id,
      @Valid @RequestBody StoryMoveRequest request) {
    return StoryResponse.from(storyService.move(id, request.status(), request.afterId()));
  }

  @Operation(summary = "Take a story to a sprint or to the backlog")
  @PatchMapping("/{id}/place")
  public StoryResponse placeStory(
      @Parameter(example = "42") @PathVariable Long id, @RequestBody StoryPlaceRequest request) {
    return StoryResponse.from(storyService.place(id, request.sprintId(), request.status()));
  }

  @Operation(summary = "Archive a story", description = "It leaves every list. Nothing is deleted.")
  @PostMapping("/{id}/archive")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void archiveStory(@Parameter(example = "42") @PathVariable Long id) {
    storyService.archive(id);
  }

  @Operation(
      summary = "Bring back an archived story",
      description = "To the end of its column, or to the backlog if its sprint is over.")
  @PostMapping("/{id}/restore")
  public StoryResponse restoreStory(@Parameter(example = "42") @PathVariable Long id) {
    return StoryResponse.from(storyService.restore(id));
  }
}
