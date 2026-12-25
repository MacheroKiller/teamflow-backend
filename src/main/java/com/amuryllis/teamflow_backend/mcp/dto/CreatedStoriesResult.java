package com.amuryllis.teamflow_backend.mcp.dto;

import java.util.List;
import java.util.UUID;

public record CreatedStoriesResult(
    boolean isWaitingForApproval, UUID batchId, List<Item> stories, String boardUrl) {

  public record Item(Long id, Integer ref, String title, String url) {}
}
