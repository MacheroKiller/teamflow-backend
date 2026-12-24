package com.amuryllis.teamflow_backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record LoginResponse(
    @Schema(
            example = "eyJhbGciOiJIUzUxMiJ9.eyJzdWIiOiJtYXlhIn0.c2lnbmF0dXJl",
            description = "Of a web session. It lasts 8 hours")
        String token) {

  /** With its logs on, Spring writes what it answers: the token must not be there. */
  @Override
  public String toString() {
    return "LoginResponse[token=hidden]";
  }
}
