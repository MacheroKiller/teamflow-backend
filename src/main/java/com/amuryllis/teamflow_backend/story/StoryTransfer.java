package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.change.Author;
import com.amuryllis.teamflow_backend.change.ChangeLog;
import com.amuryllis.teamflow_backend.change.FieldChange;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * What happens to the stories of a sprint that finishes or is deleted. Whoever calls it has already
 * locked the project.
 */
@Component
public class StoryTransfer {

  private final StoryWriter writer;
  private final ChangeLog changeLog;

  StoryTransfer(StoryWriter writer, ChangeLog changeLog) {
    this.writer = writer;
    this.changeLog = changeLog;
  }

  /** To the end of a planned sprint, or of the backlog when it is null, in the order they come. */
  public void move(Author author, List<Story> stories, Sprint to) {
    List<List<FieldChange>> changes = writer.append(stories, to);
    for (int i = 0; i < stories.size(); i++) {
      changeLog.record(author, stories.get(i), ChangeType.MOVED, changes.get(i));
    }
  }

  public void discard(Author author, List<Story> proposals) {
    for (Story story : proposals) {
      story.archive();
      changeLog.record(author, story, ChangeType.DISCARDED, List.of());
    }
  }
}
