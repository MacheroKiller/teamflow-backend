package com.amuryllis.teamflow_backend.project;

/** Published when a project of a workspace is new or has another name, for all its members. */
public record ProjectsChanged(Long workspaceId) {}
