package com.amuryllis.teamflow_backend.change.dto;

import com.amuryllis.teamflow_backend.change.StoryChange;
import com.amuryllis.teamflow_backend.token.enums.TokenKind;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.media.Schema;

/** The person, and the program of theirs that did it, if any. */
public record ChangeAuthorResponse(
    UserResponse user,
    @Schema(
            example = "Claude",
            description = "The name of the token. Null when the person did it from the web")
        String program,
    @Schema(example = "ASSISTANT", description = "Null when the person did it from the web")
        TokenKind kind) {

  static ChangeAuthorResponse from(StoryChange change) {
    var token = change.getToken();
    return new ChangeAuthorResponse(
        UserResponse.from(change.getAuthor()),
        token == null ? null : token.getName(),
        token == null ? null : token.getKind());
  }
}
