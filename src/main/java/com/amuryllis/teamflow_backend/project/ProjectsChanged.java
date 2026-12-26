package com.amuryllis.teamflow_backend.project;

/**
 * Published when a project of a workspace is new or has another name, or when its members change,
 * for all of them. `gone` is who has just left it, or null.
 */
public record ProjectsChanged(Long workspaceId, String gone) {

  public ProjectsChanged(Long workspaceId) {
    this(workspaceId, null);
  }
}
