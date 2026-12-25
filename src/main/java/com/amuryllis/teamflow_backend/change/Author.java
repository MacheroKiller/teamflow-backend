package com.amuryllis.teamflow_backend.change;

import com.amuryllis.teamflow_backend.token.PersonalAccessToken;
import com.amuryllis.teamflow_backend.token.enums.TokenKind;
import com.amuryllis.teamflow_backend.user.AppUser;
import java.util.UUID;

/**
 * Who makes a request: a person from the web (`token` is null) or a program of theirs. What one
 * request of a program does shares `batchId`, to undo it together.
 */
public record Author(AppUser user, PersonalAccessToken token, UUID batchId) {

  public boolean isAssistant() {
    return token != null && token.getKind() == TokenKind.ASSISTANT;
  }

  /** The same one, with a batch even if it is a person. */
  public Author inBatch() {
    return batchId != null ? this : new Author(user, token, UUID.randomUUID());
  }
}
