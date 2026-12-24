package com.amuryllis.teamflow_backend.user.dto;

import com.amuryllis.teamflow_backend.user.AppUser;

public record UserResponse(Long id, String username, String displayName) {
  public static UserResponse from(AppUser user) {
    String displayName = user.getDisplayName();
    return new UserResponse(
        user.getId(),
        user.getUsername(),
        displayName == null || displayName.isBlank() ? user.getUsername() : displayName);
  }
}
