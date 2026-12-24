package com.amuryllis.teamflow_backend.user;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Session")
@RestController
public class UserController {

  private final AppUserRepository appUserRepository;
  private final CurrentUser currentUser;

  public UserController(AppUserRepository appUserRepository, CurrentUser currentUser) {
    this.appUserRepository = appUserRepository;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Get the user of the token")
  @GetMapping("/api/v1/me")
  public UserResponse getMe() {
    return appUserRepository
        .findByUsername(currentUser.username())
        .map(UserResponse::from)
        .orElseThrow(() -> new NotFoundException("User", currentUser.username()));
  }
}
