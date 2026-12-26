package com.amuryllis.teamflow_backend.account;

import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * How much one account can keep. Everything in a workspace counts for its owner, whoever creates
 * it. With several owners, each one has to have room.
 */
@Component
public class AccountLimits {

  private final WorkspaceMemberRepository memberRepository;
  private final int workspaces;
  private final int projects;
  private final int sprints;
  private final int stories;

  AccountLimits(
      WorkspaceMemberRepository memberRepository,
      @Value("${app.limits.workspaces}") int workspaces,
      @Value("${app.limits.projects}") int projects,
      @Value("${app.limits.sprints}") int sprints,
      @Value("${app.limits.stories}") int stories) {
    this.memberRepository = memberRepository;
    this.workspaces = workspaces;
    this.projects = projects;
    this.sprints = sprints;
    this.stories = stories;
  }

  public void checkWorkspaces(String username) {
    check(List.of(memberRepository.countOwned(username)), 1, workspaces, "workspaces");
  }

  public void checkProjects(Long workspaceId) {
    check(memberRepository.countProjects(workspaceId), 1, projects, "projects");
  }

  public void checkSprints(Long workspaceId) {
    check(memberRepository.countSprints(workspaceId), 1, sprints, "sprints");
  }

  /** Also the archived ones, because their rows stay. */
  public void checkStories(Long workspaceId, int added) {
    check(memberRepository.countStories(workspaceId), added, stories, "stories");
  }

  private static void check(List<Long> ofEachOwner, int added, int most, String what) {
    if (ofEachOwner.stream().anyMatch(count -> count + added > most)) {
      throw new ConflictException(
          "An account can have %,d %s at most, and there is no room for more."
              .formatted(most, what));
    }
  }
}
