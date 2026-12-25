package com.amuryllis.teamflow_backend.story.dto;

import com.amuryllis.teamflow_backend.story.Story;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record ProposalResponse(
    @Schema(example = "Claude", description = "The assistant that proposes it") String author,
    @Schema(example = "3", description = "The person whose assistant it is") Long userId,
    @Schema(
            example = "6f1c1c1e-0d8e-4a55-9a37-0a7c3b1f7a52",
            description = "Shared by everything proposed in the same request")
        UUID batchId) {

  static ProposalResponse from(Story story) {
    return story.isProposal()
        ? new ProposalResponse(
            story.getProposedBy().getName(),
            story.getProposedBy().getUser().getId(),
            story.getProposedBatchId())
        : null;
  }
}
