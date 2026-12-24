package com.amuryllis.teamflow_backend.workspace;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import com.amuryllis.teamflow_backend.workspace.enums.WorkspaceRole;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkspaceService {

  private final WorkspaceRepository workspaceRepository;
  private final WorkspaceMemberRepository memberRepository;
  private final AppUserRepository appUserRepository;
  private final CurrentUser currentUser;

  public WorkspaceService(
      WorkspaceRepository workspaceRepository,
      WorkspaceMemberRepository memberRepository,
      AppUserRepository appUserRepository,
      CurrentUser currentUser) {
    this.workspaceRepository = workspaceRepository;
    this.memberRepository = memberRepository;
    this.appUserRepository = appUserRepository;
    this.currentUser = currentUser;
  }

  @Transactional(readOnly = true)
  public List<Workspace> list() {
    return workspaceRepository.findAllForMember(currentUser.username());
  }

  @Transactional(readOnly = true)
  public Workspace get(Long id) {
    return workspaceRepository
        .findForMember(id, currentUser.username())
        .orElseThrow(() -> new NoSuchElementException("Workspace not found: " + id));
  }

  /** The creator becomes its owner; otherwise nobody could open it. */
  @Transactional
  public Workspace create(String name) {
    AppUser owner =
        appUserRepository
            .findByUsername(currentUser.username())
            .orElseThrow(() -> new NoSuchElementException("User not found"));

    Workspace workspace = workspaceRepository.save(new Workspace(name));
    memberRepository.save(new WorkspaceMember(workspace, owner, WorkspaceRole.OWNER));
    return workspace;
  }
}
