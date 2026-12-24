package com.amuryllis.teamflow_backend.user;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import java.util.NoSuchElementException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UserController {

  private final AppUserRepository appUserRepository;
  private final CurrentUser currentUser;

  public UserController(AppUserRepository appUserRepository, CurrentUser currentUser) {
    this.appUserRepository = appUserRepository;
    this.currentUser = currentUser;
  }

  @GetMapping("/api/me")
  public UserResponse me() {
    return appUserRepository
        .findByUsername(currentUser.username())
        .map(UserResponse::from)
        .orElseThrow(() -> new NoSuchElementException("User not found"));
  }
}
