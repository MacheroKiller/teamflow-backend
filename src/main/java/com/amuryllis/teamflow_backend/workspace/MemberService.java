package com.amuryllis.teamflow_backend.workspace;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.error.ForbiddenException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.project.ProjectsChanged;
import com.amuryllis.teamflow_backend.story.StoryAssignments;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import com.amuryllis.teamflow_backend.workspace.enums.WorkspaceRole;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Who can open a workspace. Its owners decide it, and only from the web. */
@Service
public class MemberService {

  private final WorkspaceService workspaceService;
  private final WorkspaceRepository workspaceRepository;
  private final WorkspaceMemberRepository memberRepository;
  private final AppUserRepository userRepository;
  private final StoryAssignments assignments;
  private final CurrentUser currentUser;
  private final ApplicationEventPublisher events;

  MemberService(
      WorkspaceService workspaceService,
      WorkspaceRepository workspaceRepository,
      WorkspaceMemberRepository memberRepository,
      AppUserRepository userRepository,
      StoryAssignments assignments,
      CurrentUser currentUser,
      ApplicationEventPublisher events) {
    this.workspaceService = workspaceService;
    this.workspaceRepository = workspaceRepository;
    this.memberRepository = memberRepository;
    this.userRepository = userRepository;
    this.assignments = assignments;
    this.currentUser = currentUser;
    this.events = events;
  }

  @Transactional(readOnly = true)
  public Page<WorkspaceMember> list(Long workspaceId, Pageable pageable) {
    workspaceService.get(workspaceId);
    return memberRepository.findPage(workspaceId, pageable);
  }

  @Transactional
  public WorkspaceMember add(Long workspaceId, String username) {
    Workspace workspace = getToChange(workspaceId);
    requireOwner(workspaceId);
    AppUser user =
        userRepository
            .findInAnyCase(username.strip())
            .orElseThrow(() -> new NotFoundException("User", username.strip()));
    if (memberRepository.findMember(workspaceId, user.getId()).isPresent()) {
      throw new ConflictException("%s is already a member".formatted(user.getUsername()));
    }
    WorkspaceMember member =
        memberRepository.save(new WorkspaceMember(workspace, user, WorkspaceRole.MEMBER));
    events.publishEvent(new ProjectsChanged(workspaceId));
    return member;
  }

  /**
   * What they had assigned is left without anybody, except in the finished sprints. Everybody can
   * also leave on their own: nobody asks them before adding them.
   */
  @Transactional
  public void remove(Long workspaceId, Long userId) {
    getToChange(workspaceId);
    boolean isOwner = memberRepository.isOwner(workspaceId, currentUser.username());
    WorkspaceMember member =
        memberRepository
            .findOne(workspaceId, userId)
            .orElseThrow(() -> new NotFoundException("Member", userId));
    String username = member.getUser().getUsername();
    if (!isOwner && !username.equals(currentUser.username())) {
      requireOwner(workspaceId);
    }
    if (member.getRole() == WorkspaceRole.OWNER && memberRepository.countOwners(workspaceId) == 1) {
      throw new ConflictException(
          "%s is the only owner, and a workspace cannot be left without one".formatted(username));
    }
    // Before leaving: whoever leaves on their own can still sign what changes.
    assignments.clear(workspaceId, member.getUser());
    memberRepository.delete(member);
    events.publishEvent(new ProjectsChanged(workspaceId, username));
  }

  /** One change at a time, or two owners could take each other out. */
  private Workspace getToChange(Long workspaceId) {
    currentUser.requirePerson();
    workspaceRepository.lock(workspaceId);
    return workspaceService.get(workspaceId);
  }

  private void requireOwner(Long workspaceId) {
    if (!memberRepository.isOwner(workspaceId, currentUser.username())) {
      throw new ForbiddenException("Only an owner of the workspace can do this");
    }
  }
}
