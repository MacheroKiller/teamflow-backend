package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.change.FieldChange;
import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.ToIntFunction;
import org.springframework.stereotype.Component;

/**
 * What every change of a story shares. They all lock the project first, so they happen one after
 * another: the order of a column never breaks, and the ids of the changes follow the order in which
 * they are saved.
 */
@Component
class StoryWriter {

  private static final String BACKLOG = "Backlog";

  private final StoryRepository storyRepository;
  private final ProjectRepository projectRepository;
  private final CurrentUser currentUser;
  private final EntityManager entityManager;

  StoryWriter(
      StoryRepository storyRepository,
      ProjectRepository projectRepository,
      CurrentUser currentUser,
      EntityManager entityManager) {
    this.storyRepository = storyRepository;
    this.projectRepository = projectRepository;
    this.currentUser = currentUser;
    this.entityManager = entityManager;
  }

  Story get(Long id) {
    return storyRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NotFoundException("Story", id));
  }

  Story getToChange(Long id) {
    Story story = lock(get(id));
    if (story.getArchivedAt() != null) {
      throw new NotFoundException("Story", id);
    }
    return story;
  }

  /** A proposal has no place on the board until a person accepts it. */
  Story getAcceptedToChange(Long id) {
    Story story = getToChange(id);
    if (story.isProposal()) {
      throw new ConflictException(
          "Story #%d is a proposal. A person has to accept it first.".formatted(story.getRef()));
    }
    return story;
  }

  /** The story as the previous change left it, which may have ended while this one waited. */
  Story lock(Story story) {
    projectRepository.lock(story.getProject().getId());
    entityManager.refresh(story);
    return story;
  }

  /** What changes when the story goes to that place. Empty when it was already there. */
  List<FieldChange> put(
      Story story, Sprint sprint, StoryStatus status, ToIntFunction<List<Long>> index) {
    Sprint oldSprint = story.getSprint();
    StoryStatus oldStatus = story.getStatus();
    int oldPosition = column(story, oldSprint, oldStatus).indexOf(story.getId());

    List<Long> column = column(story, sprint, status);
    column.remove(story.getId());
    int position = index.applyAsInt(column);
    if (status == oldStatus && sameId(sprint, oldSprint) && position == oldPosition) {
      return List.of();
    }
    column.add(position, story.getId());

    storyRepository.setPlace(story.getId(), sprint, status, OffsetDateTime.now());
    for (int i = 0; i < column.size(); i++) {
      storyRepository.setPosition(column.get(i), i);
    }
    // Those updates go straight to the database: read the story again.
    entityManager.refresh(story);

    return List.of(
        FieldChange.of(FieldChange.STATUS, oldStatus, status),
        FieldChange.named(
            FieldChange.SPRINT, id(oldSprint), id(sprint), name(oldSprint), name(sprint)),
        FieldChange.of(FieldChange.POSITION, oldPosition, position));
  }

  /** Back to the end of its column, or to the backlog if its sprint is over. */
  List<FieldChange> restore(Story story) {
    story.restore();
    storyRepository.saveAndFlush(story);

    Sprint sprint = story.getSprint();
    return sprint != null && sprint.getStatus() == SprintStatus.ACTIVE
        ? put(story, sprint, story.getStatus(), List::size)
        : put(story, null, StoryStatus.TODO, List::size);
  }

  /** The ids of a column in order. Without a sprint, the ones of the backlog. */
  List<Long> column(Story story, Sprint sprint, StoryStatus status) {
    return new ArrayList<>(
        storyRepository.findColumn(story.getProject().getId(), id(sprint), status));
  }

  private static boolean sameId(Sprint one, Sprint other) {
    return Objects.equals(id(one), id(other));
  }

  private static Long id(Sprint sprint) {
    return sprint == null ? null : sprint.getId();
  }

  private static String name(Sprint sprint) {
    return sprint == null ? BACKLOG : sprint.getName();
  }
}
