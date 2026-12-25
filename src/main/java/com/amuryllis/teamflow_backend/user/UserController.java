package com.amuryllis.teamflow_backend.user;

import com.amuryllis.teamflow_backend.account.AccountService;
import com.amuryllis.teamflow_backend.account.dto.PasswordRequest;
import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.auth.dto.LoginResponse;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.ratelimit.LoginLimiter;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Session")
@RestController
public class UserController {

  private final AppUserRepository appUserRepository;
  private final CurrentUser currentUser;
  private final AccountService accountService;
  private final LoginLimiter loginLimiter;

  public UserController(
      AppUserRepository appUserRepository,
      CurrentUser currentUser,
      AccountService accountService,
      LoginLimiter loginLimiter) {
    this.appUserRepository = appUserRepository;
    this.currentUser = currentUser;
    this.accountService = accountService;
    this.loginLimiter = loginLimiter;
  }

  @Operation(summary = "Get the user of the token")
  @GetMapping("/api/v1/me")
  public UserResponse getMe() {
    return appUserRepository
        .findByUsername(currentUser.username())
        .map(UserResponse::from)
        .orElseThrow(() -> new NotFoundException("User", currentUser.username()));
  }

  @Operation(
      summary = "Change the password",
      description =
          """
          Only from the web. It closes every other session, and answers with a new one for whoever
          asks. The API tokens keep working unless `revokeTokens` is true.""")
  @PutMapping("/api/v1/me/password")
  public LoginResponse changePassword(@Valid @RequestBody PasswordRequest request) {
    currentUser.requirePerson();
    String attempt = loginLimiter.attempt(currentUser.username());
    LoginResponse session = accountService.changePassword(request);
    loginLimiter.succeeded(attempt);
    return session;
  }
}
