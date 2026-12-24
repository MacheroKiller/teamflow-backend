package com.amuryllis.teamflow_backend.token.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record NewTokenResponse(
    @Schema(
            example = "tf_pat_3nJ0c5kq8Yv2LmR7tWb1ZdXs6HpQf4UgAe9iOoN_x9Qe",
            description = "The whole token. It is never shown again")
        String token,
    TokenResponse details) {

  /** With its logs on, Spring writes what it answers: the token must not be there. */
  @Override
  public String toString() {
    return "NewTokenResponse[token=hidden, details=" + details + "]";
  }
}
