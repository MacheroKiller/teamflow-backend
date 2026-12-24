package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.project.ProjectService;
import com.amuryllis.teamflow_backend.story.dto.StoryRequest;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StoryService {

  private final StoryRepository storyRepository;
  private final ProjectService projectService;
  private final WorkspaceMemberRepository memberRepository;
  private final CurrentUser currentUser;

  public StoryService(
      StoryRepository storyRepository,
      ProjectService projectService,
      WorkspaceMemberRepository memberRepository,
      CurrentUser currentUser) {
    this.storyRepository = storyRepository;
    this.projectService = projectService;
    this.memberRepository = memberRepository;
    this.currentUser = currentUser;
  }

  @Transactional(readOnly = true)
  public List<Story> listByProject(Long projectId) {
    Project project = projectService.get(projectId);
    return storyRepository.findByProjectId(project.getId());
  }

  @Transactional
  public Story create(StoryRequest request) {
    Project project = projectService.get(request.projectId());

    Story story = new Story(project, request.title(), request.description());
    return storyRepository.save(story);
  }

  @Transactional
  public Story updateStatus(Long storyId, StoryStatus newStatus) {
    Story story = get(storyId);

    story.updateStatus(newStatus);
    return storyRepository.save(story);
  }

  @Transactional
  public Story assign(Long storyId, Long assigneeId) {
    Story story = get(storyId);

    AppUser assignee = null;
    if (assigneeId != null) {
      assignee =
          memberRepository
              .findMember(story.getProject().getWorkspace().getId(), assigneeId)
              .orElseThrow(() -> new NoSuchElementException("User not found: " + assigneeId));
    }

    story.assignTo(assignee);
    return storyRepository.save(story);
  }

  private Story get(Long id) {
    return storyRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NoSuchElementException("Story not found: " + id));
  }
}
