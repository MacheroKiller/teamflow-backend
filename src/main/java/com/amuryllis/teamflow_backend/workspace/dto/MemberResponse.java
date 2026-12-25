package com.amuryllis.teamflow_backend.workspace.dto;

import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMember;
import com.amuryllis.teamflow_backend.workspace.enums.WorkspaceRole;
import io.swagger.v3.oas.annotations.media.Schema;

public record MemberResponse(
    @Schema(example = "3", description = "Of the user") Long id,
    @Schema(example = "maya") String username,
    @Schema(example = "Maya Chen") String displayName,
    @Schema(example = "OWNER") WorkspaceRole role) {

  public static MemberResponse from(WorkspaceMember member) {
    UserResponse user = UserResponse.from(member.getUser());
    return new MemberResponse(
        user.id(), user.username(), user.displayName(), member.getRole());
  }
}
