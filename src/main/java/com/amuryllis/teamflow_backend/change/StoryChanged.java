package com.amuryllis.teamflow_backend.change;

/**
 * Published when a change is written, for whoever has its project open. `storyId` is null when any
 * story may look different, because a sprint or the project changed.
 */
public record StoryChanged(Long projectId, Long changeId, Long storyId) {}
