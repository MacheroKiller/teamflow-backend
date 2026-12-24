package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.project.ProjectService;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.SprintRepository;
import com.amuryllis.teamflow_backend.story.dto.StoryRequest;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.function.ToIntFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StoryService {

  private final StoryRepository storyRepository;
  private final ProjectService projectService;
  private final ProjectRepository projectRepository;
  private final SprintRepository sprintRepository;
  private final WorkspaceMemberRepository memberRepository;
  private final CurrentUser currentUser;
  private final EntityManager entityManager;

  public StoryService(
      StoryRepository storyRepository,
      ProjectService projectService,
      ProjectRepository projectRepository,
      SprintRepository sprintRepository,
      WorkspaceMemberRepository memberRepository,
      CurrentUser currentUser,
      EntityManager entityManager) {
    this.storyRepository = storyRepository;
    this.projectService = projectService;
    this.projectRepository = projectRepository;
    this.sprintRepository = sprintRepository;
    this.memberRepository = memberRepository;
    this.currentUser = currentUser;
    this.entityManager = entityManager;
  }

  @Transactional(readOnly = true)
  public List<Story> listByProject(Long projectId) {
    Project project = projectService.get(projectId);
    return storyRepository.findByProjectId(project.getId());
  }

  @Transactional
  public Story create(StoryRequest request) {
    Project project = projectService.get(request.projectId());
    Sprint sprint = request.sprintId() == null ? null : sprint(project, request.sprintId());

    Story story = new Story(project, request.title().strip(), request.description());
    if (request.assigneeId() != null) {
      story.assignTo(member(project, request.assigneeId()));
    }

    projectRepository.lock(project.getId());
    story.placeAt(sprint, column(story, sprint, StoryStatus.TODO).size());
    return storyRepository.saveAndFlush(story);
  }

  /** Changes the column and leaves the story at its end, unless it was already there. */
  @Transactional
  public Story updateStatus(Long storyId, StoryStatus newStatus) {
    Story story = get(storyId);
    return story.getStatus() == newStatus ? story : place(story, newStatus, List::size);
  }

  /** Goes right after `afterId`, first when it is null, or last if that story left the column. */
  @Transactional
  public Story move(Long storyId, StoryStatus status, Long afterId) {
    return place(
        get(storyId),
        status,
        column -> {
          if (afterId == null) return 0;
          int index = column.indexOf(afterId);
          return index < 0 ? column.size() : index + 1;
        });
  }

  @Transactional
  public Story assign(Long storyId, Long assigneeId) {
    Story story = get(storyId);
    story.assignTo(assigneeId == null ? null : member(story.getProject(), assigneeId));
    return storyRepository.save(story);
  }

  private Story place(Story story, StoryStatus status, ToIntFunction<List<Long>> index) {
    projectRepository.lock(story.getProject().getId());

    List<Long> column = column(story, story.getSprint(), status);
    column.remove(story.getId());
    column.add(index.applyAsInt(column), story.getId());

    storyRepository.setStatus(story.getId(), status, OffsetDateTime.now());
    for (int position = 0; position < column.size(); position++) {
      storyRepository.setPosition(column.get(position), position);
    }

    // Those updates go straight to the database: read the story again.
    entityManager.refresh(story);
    return story;
  }

  private List<Long> column(Story story, Sprint sprint, StoryStatus status) {
    return new ArrayList<>(
        storyRepository.findColumn(
            story.getProject().getId(), sprint == null ? null : sprint.getId(), status));
  }

  private AppUser member(Project project, Long userId) {
    return memberRepository
        .findMember(project.getWorkspace().getId(), userId)
        .orElseThrow(() -> new NoSuchElementException("User not found: " + userId));
  }

  private Sprint sprint(Project project, Long sprintId) {
    return sprintRepository
        .findByIdAndProjectId(sprintId, project.getId())
        .orElseThrow(() -> new NoSuchElementException("Sprint not found: " + sprintId));
  }

  private Story get(Long id) {
    return storyRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NoSuchElementException("Story not found: " + id));
  }
}
