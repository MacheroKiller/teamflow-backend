package com.amuryllis.teamflow_backend.sprint;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.ProjectService;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintReportResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintReportResponse.ByAssignee;
import com.amuryllis.teamflow_backend.sprint.dto.SprintReportResponse.ReportStory;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.sprint.dto.StoryCounts;
import com.amuryllis.teamflow_backend.story.Story;
import com.amuryllis.teamflow_backend.story.StoryRepository;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SprintService {

  private final SprintRepository sprintRepository;
  private final StoryRepository storyRepository;
  private final ProjectService projectService;
  private final CurrentUser currentUser;

  public SprintService(
      SprintRepository sprintRepository,
      StoryRepository storyRepository,
      ProjectService projectService,
      CurrentUser currentUser) {
    this.sprintRepository = sprintRepository;
    this.storyRepository = storyRepository;
    this.projectService = projectService;
    this.currentUser = currentUser;
  }

  @Transactional(readOnly = true)
  public Page<Sprint> list(Long projectId, Pageable pageable) {
    projectService.get(projectId);
    return sprintRepository.findByProjectIdOrderByIdDesc(projectId, pageable);
  }

  @Transactional(readOnly = true)
  public SprintReportResponse report(Long sprintId) {
    Sprint sprint =
        sprintRepository
            .findForMember(sprintId, currentUser.username())
            .orElseThrow(() -> new NotFoundException("Sprint", sprintId));
    List<Story> stories = storyRepository.findSprintWithAssignees(sprintId);

    return new SprintReportResponse(
        SprintResponse.from(sprint),
        ProjectResponse.from(sprint.getProject()),
        StoryCounts.of(stories),
        byAssignee(stories),
        stories.stream()
            .filter(story -> story.getStatus() == StoryStatus.DONE)
            .map(ReportStory::from)
            .toList(),
        stories.stream()
            .filter(story -> story.getStatus() != StoryStatus.DONE)
            // The enum goes from left to right on the board: the most advanced first.
            .sorted(Comparator.comparing(Story::getStatus).reversed())
            .map(ReportStory::from)
            .toList());
  }

  private static List<ByAssignee> byAssignee(List<Story> stories) {
    return stories.stream()
        .collect(
            Collectors.groupingBy(
                story -> Optional.ofNullable(story.getAssignee()).map(UserResponse::from)))
        .entrySet()
        .stream()
        .map(group -> new ByAssignee(group.getKey().orElse(null), StoryCounts.of(group.getValue())))
        .sorted(
            Comparator.comparing(
                ByAssignee::assignee,
                Comparator.nullsLast(
                    Comparator.comparing(UserResponse::displayName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(UserResponse::id))))
        .toList();
  }
}
