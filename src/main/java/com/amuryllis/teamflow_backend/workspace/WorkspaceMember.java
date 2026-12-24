package com.amuryllis.teamflow_backend.workspace;

import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.workspace.enums.WorkspaceRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;

@Entity
@Table(name = "workspace_members")
@Getter
public class WorkspaceMember {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "workspace_id", nullable = false)
  private Workspace workspace;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private AppUser user;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private WorkspaceRole role;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  protected WorkspaceMember() {}

  public WorkspaceMember(Workspace workspace, AppUser user, WorkspaceRole role) {
    this.workspace = workspace;
    this.user = user;
    this.role = role;
    this.createdAt = OffsetDateTime.now();
  }
}
