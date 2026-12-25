package com.amuryllis.teamflow_backend.workspace;

import com.amuryllis.teamflow_backend.account.AccountLimits;
import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import com.amuryllis.teamflow_backend.workspace.enums.WorkspaceRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkspaceService {

  private final WorkspaceRepository workspaceRepository;
  private final WorkspaceMemberRepository memberRepository;
  private final AppUserRepository appUserRepository;
  private final CurrentUser currentUser;
  private final AccountLimits limits;

  public WorkspaceService(
      WorkspaceRepository workspaceRepository,
      WorkspaceMemberRepository memberRepository,
      AppUserRepository appUserRepository,
      CurrentUser currentUser,
      AccountLimits limits) {
    this.workspaceRepository = workspaceRepository;
    this.memberRepository = memberRepository;
    this.appUserRepository = appUserRepository;
    this.currentUser = currentUser;
    this.limits = limits;
  }

  @Transactional(readOnly = true)
  public Page<Workspace> list(Pageable pageable) {
    return workspaceRepository.findAllForMember(currentUser.username(), pageable);
  }

  @Transactional(readOnly = true)
  public Workspace get(Long id) {
    return workspaceRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NotFoundException("Workspace", id));
  }

  /** The creator becomes its owner; otherwise nobody could open it. */
  @Transactional
  public Workspace create(String name) {
    currentUser.requireNotAssistant();
    limits.checkWorkspaces(currentUser.username());
    AppUser owner =
        appUserRepository
            .findByUsername(currentUser.username())
            .orElseThrow(() -> new NotFoundException("User", currentUser.username()));

    Workspace workspace = workspaceRepository.save(new Workspace(name));
    memberRepository.save(new WorkspaceMember(workspace, owner, WorkspaceRole.OWNER));
    return workspace;
  }
}
