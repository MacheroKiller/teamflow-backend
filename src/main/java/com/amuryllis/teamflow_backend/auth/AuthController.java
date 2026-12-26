package com.amuryllis.teamflow_backend.auth;

import com.amuryllis.teamflow_backend.account.AccountService;
import com.amuryllis.teamflow_backend.account.RecoveryService;
import com.amuryllis.teamflow_backend.account.dto.RecoveryPasswordRequest;
import com.amuryllis.teamflow_backend.account.dto.RecoveryRequest;
import com.amuryllis.teamflow_backend.account.dto.RecoveryResponse;
import com.amuryllis.teamflow_backend.account.dto.SignUpRequest;
import com.amuryllis.teamflow_backend.auth.dto.EntryOptionsResponse;
import com.amuryllis.teamflow_backend.auth.dto.LoginRequest;
import com.amuryllis.teamflow_backend.auth.dto.LoginResponse;
import com.amuryllis.teamflow_backend.ratelimit.CodeLimiter;
import com.amuryllis.teamflow_backend.ratelimit.LoginLimiter;
import com.amuryllis.teamflow_backend.ratelimit.SignUpLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Session", description = "How the web logs in. A program should use a personal token")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthenticationManager authenticationManager;
  private final AccountService accountService;
  private final LoginLimiter loginLimiter;
  private final SignUpLimiter signUpLimiter;
  private final RecoveryService recoveryService;
  private final CodeLimiter codeLimiter;

  public AuthController(
      AuthenticationManager authenticationManager,
      AccountService accountService,
      LoginLimiter loginLimiter,
      SignUpLimiter signUpLimiter,
      RecoveryService recoveryService,
      CodeLimiter codeLimiter) {
    this.authenticationManager = authenticationManager;
    this.accountService = accountService;
    this.loginLimiter = loginLimiter;
    this.signUpLimiter = signUpLimiter;
    this.recoveryService = recoveryService;
    this.codeLimiter = codeLimiter;
  }

  @Operation(
      summary = "Create an account",
      description =
          """
          It gets a workspace of its own, with an empty project, and an open session. Only an email
          that its owner confirmed can recover a lost password.""")
  @SecurityRequirements
  @PostMapping("/signup")
  @ResponseStatus(HttpStatus.CREATED)
  public LoginResponse signUp(
      @Valid @RequestBody SignUpRequest request, HttpServletRequest httpRequest) {
    String attempt = signUpLimiter.attempt(httpRequest);
    try {
      return accountService.signUp(request);
    } catch (RuntimeException e) {
      signUpLimiter.failed(attempt);
      throw e;
    }
  }

  @Operation(summary = "Log in with username and password")
  @SecurityRequirements
  @PostMapping("/login")
  public LoginResponse login(
      @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
    String attempt = loginLimiter.attempt(httpRequest, request.username());
    Authentication user =
        authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(request.username(), request.password()));
    loginLimiter.succeeded(attempt);
    return accountService.openSession(user.getName());
  }

  @Operation(summary = "Get what the login can offer")
  @SecurityRequirements
  @GetMapping("/options")
  public EntryOptionsResponse options() {
    return new EntryOptionsResponse(recoveryService.isOffered());
  }

  @Operation(
      summary = "Ask for a code to change a lost password",
      description =
          """
          The answer is always the same, whether the email has an account or not. The code lasts 10
          minutes, works once and takes 5 attempts. Asking for another one cancels it.""")
  @SecurityRequirements
  @PostMapping("/recovery")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public RecoveryResponse recover(
      @Valid @RequestBody RecoveryRequest request, HttpServletRequest httpRequest) {
    recoveryService.requireOffered();
    codeLimiter.ask(httpRequest, request.email());
    recoveryService.ask(request.email());
    return RecoveryResponse.always();
  }

  @Operation(
      summary = "Change a lost password with its code",
      description =
          """
          It closes every session and answers with a new one. The API tokens keep working unless
          `revokeTokens` is true. A code that is wrong, expired or used, and an email without an
          account, all get the same answer.""")
  @SecurityRequirements
  @PostMapping("/recovery/password")
  public LoginResponse changeLostPassword(
      @Valid @RequestBody RecoveryPasswordRequest request, HttpServletRequest httpRequest) {
    recoveryService.requireOffered();
    codeLimiter.check(httpRequest);
    return recoveryService.changePassword(request);
  }
}
