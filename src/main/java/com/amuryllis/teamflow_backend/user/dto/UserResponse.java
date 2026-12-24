package com.amuryllis.teamflow_backend.user.dto;

import com.amuryllis.teamflow_backend.user.AppUser;
import io.swagger.v3.oas.annotations.media.Schema;

public record UserResponse(
    @Schema(example = "3") Long id,
    @Schema(example = "maya") String username,
    @Schema(example = "Maya Chen") String displayName) {

  public static UserResponse from(AppUser user) {
    String displayName = user.getDisplayName();
    return new UserResponse(
        user.getId(),
        user.getUsername(),
        displayName == null || displayName.isBlank() ? user.getUsername() : displayName);
  }
}
