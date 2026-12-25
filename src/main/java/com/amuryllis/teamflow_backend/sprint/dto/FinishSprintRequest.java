package com.amuryllis.teamflow_backend.sprint.dto;

import com.amuryllis.teamflow_backend.sprint.enums.PendingProposals;
import io.swagger.v3.oas.annotations.media.Schema;

public record FinishSprintRequest(
    @Schema(
            example = "15",
            description =
                "The planned sprint where the stories that are not done go. Null is the backlog")
        Long moveTo,
    @Schema(
            example = "KEEP",
            description =
                "Only needed when there are proposals waiting. `KEEP` takes them where the"
                    + " unfinished stories go, still as proposals")
        PendingProposals proposals) {}
