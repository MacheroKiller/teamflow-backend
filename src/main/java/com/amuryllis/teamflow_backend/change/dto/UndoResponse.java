package com.amuryllis.teamflow_backend.change.dto;

import com.amuryllis.teamflow_backend.change.StoryChange;
import com.amuryllis.teamflow_backend.story.Story;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * What was undone, and what stays because somebody changed it after the request. A story without
 * later changes stays because its sprint is finished.
 */
public record UndoResponse(
    @Schema(example = "4", description = "How many stories went back") int undone,
    List<KeptStory> kept) {

  public record KeptStory(
      @Schema(example = "42") Long id,
      @Schema(example = "12") Integer ref,
      @Schema(example = "Retry failed payment webhooks") String title,
      List<ChangeResponse> changes) {

    public static KeptStory from(Story story, List<StoryChange> changes) {
      return new KeptStory(
          story.getId(),
          story.getRef(),
          story.getTitle(),
          changes.stream().map(ChangeResponse::from).toList());
    }
  }
}
