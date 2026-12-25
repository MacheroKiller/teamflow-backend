package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.change.Author;
import com.amuryllis.teamflow_backend.change.ChangeLog;
import com.amuryllis.teamflow_backend.change.FieldChange;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** What happens to the stories of who leaves a workspace. */
@Component
public class StoryAssignments {

  private final StoryRepository storyRepository;
  private final ProjectRepository projectRepository;
  private final ChangeLog changeLog;

  StoryAssignments(
      StoryRepository storyRepository, ProjectRepository projectRepository, ChangeLog changeLog) {
    this.storyRepository = storyRepository;
    this.projectRepository = projectRepository;
    this.changeLog = changeLog;
  }

  /** A finished sprint keeps who did what. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void clear(Long workspaceId, AppUser user) {
    projectRepository.lockAll(workspaceId);
    List<Story> stories = storyRepository.findAssigned(workspaceId, user.getId());
    if (stories.isEmpty()) {
      return;
    }
    Author author = changeLog.author();
    var change =
        FieldChange.named(
            FieldChange.ASSIGNEE, user.getId(), null, UserResponse.from(user).displayName(), null);
    for (Story story : stories) {
      story.assignTo(null);
      changeLog.record(author, story, ChangeType.EDITED, List.of(change));
    }
  }
}
