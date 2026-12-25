package com.amuryllis.teamflow_backend.change;

/** Published when a change is written, for whoever has its project open. */
public record StoryChanged(Long projectId, Long changeId, Long storyId) {}
