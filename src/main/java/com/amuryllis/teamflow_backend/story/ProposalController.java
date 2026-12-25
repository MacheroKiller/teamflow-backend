package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.change.dto.UndoResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryBatchResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Proposals",
    description = "Decide what assistants propose. Only from a web session, never with a token")
@RestController
@RequestMapping("/api/v1")
public class ProposalController {

  private static final String BATCH = "6f1c1c1e-0d8e-4a55-9a37-0a7c3b1f7a52";

  private final ProposalService proposalService;
  private final UndoService undoService;

  public ProposalController(ProposalService proposalService, UndoService undoService) {
    this.proposalService = proposalService;
    this.undoService = undoService;
  }

  @Operation(summary = "Accept a proposal", description = "From then on it is one more story.")
  @PostMapping("/stories/{id}/accept")
  public StoryResponse acceptProposal(@Parameter(example = "42") @PathVariable Long id) {
    return StoryResponse.from(proposalService.accept(id));
  }

  @Operation(summary = "Discard a proposal", description = "It does not go to the archived ones.")
  @PostMapping("/stories/{id}/discard")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void discardProposal(@Parameter(example = "42") @PathVariable Long id) {
    proposalService.discard(id);
  }

  @Operation(summary = "Accept all that is left of a request")
  @PostMapping("/batches/{id}/accept")
  public StoryBatchResponse acceptBatch(@Parameter(example = BATCH) @PathVariable UUID id) {
    return new StoryBatchResponse(
        id, proposalService.acceptBatch(id).stream().map(StoryResponse::from).toList());
  }

  @Operation(
      summary = "Undo a whole request",
      description =
          "Also what was accepted of it. What somebody changed afterwards stays, and the answer"
              + " lists it.")
  @PostMapping("/batches/{id}/undo")
  public UndoResponse undoBatch(@Parameter(example = BATCH) @PathVariable UUID id) {
    return undoService.undo(id);
  }
}
