package com.amuryllis.teamflow_backend.workspace;

import com.amuryllis.teamflow_backend.page.PageQuery;
import com.amuryllis.teamflow_backend.page.PageResponse;
import com.amuryllis.teamflow_backend.workspace.dto.MemberRequest;
import com.amuryllis.teamflow_backend.workspace.dto.MemberResponse;
import com.amuryllis.teamflow_backend.workspace.dto.WorkspaceRequest;
import com.amuryllis.teamflow_backend.workspace.dto.WorkspaceResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Workspaces", description = "Only the ones the user belongs to")
@RestController
@RequestMapping("/api/v1/workspaces")
public class WorkspaceController {

  private final WorkspaceService workspaceService;
  private final MemberService memberService;

  public WorkspaceController(WorkspaceService workspaceService, MemberService memberService) {
    this.workspaceService = workspaceService;
    this.memberService = memberService;
  }

  @Operation(summary = "List workspaces")
  @GetMapping
  public PageResponse<WorkspaceResponse> listWorkspaces(@Valid @ParameterObject PageQuery page) {
    return PageResponse.of(workspaceService.list(page.pageable()), WorkspaceResponse::from);
  }

  @Operation(summary = "Get a workspace")
  @GetMapping("/{id}")
  public WorkspaceResponse getWorkspace(@Parameter(example = "1") @PathVariable Long id) {
    return WorkspaceResponse.from(workspaceService.get(id));
  }

  @Operation(
      summary = "Create a workspace",
      description = "The user becomes its owner. Not with the token of an AI assistant.")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public WorkspaceResponse createWorkspace(@Valid @RequestBody WorkspaceRequest request) {
    return WorkspaceResponse.from(workspaceService.create(request.name()));
  }

  @Operation(summary = "List the members")
  @GetMapping("/{id}/members")
  public PageResponse<MemberResponse> listMembers(
      @Parameter(example = "1") @PathVariable Long id, @Valid @ParameterObject PageQuery page) {
    return PageResponse.of(memberService.list(id, page.pageable()), MemberResponse::from);
  }

  @Operation(
      summary = "Add a member",
      description = "By the username of their account. Only an owner does it, from the web.")
  @PostMapping("/{id}/members")
  @ResponseStatus(HttpStatus.CREATED)
  public MemberResponse addMember(
      @Parameter(example = "1") @PathVariable Long id, @Valid @RequestBody MemberRequest request) {
    return MemberResponse.from(memberService.add(id, request.username()));
  }

  @Operation(
      summary = "Remove a member",
      description =
          """
          Only an owner does it, from the web, and any member can leave. The stories they had are
          left without anybody, except in the finished sprints. The last owner cannot leave.""")
  @DeleteMapping("/{id}/members/{userId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void removeMember(
      @Parameter(example = "1") @PathVariable Long id,
      @Parameter(example = "3") @PathVariable Long userId) {
    memberService.remove(id, userId);
  }
}
