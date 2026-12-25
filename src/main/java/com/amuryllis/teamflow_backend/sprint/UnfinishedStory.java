package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.story.Story;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.AppUser;
import jakarta.persistence.*;
import lombok.Getter;

/** A story that its sprint did not finish, as it was then: it goes on changing somewhere else. */
@Embeddable
@Getter
public class UnfinishedStory {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "story_id", nullable = false)
  private Story story;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private StoryStatus status;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "assignee_id")
  private AppUser assignee;

  protected UnfinishedStory() {}

  UnfinishedStory(Story story) {
    this.story = story;
    this.status = story.getStatus();
    this.assignee = story.getAssignee();
  }
}
