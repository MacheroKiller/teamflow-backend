package com.amuryllis.teamflow_backend.auth;

import com.amuryllis.teamflow_backend.auth.dto.LoginRequest;
import com.amuryllis.teamflow_backend.auth.dto.LoginResponse;
import com.amuryllis.teamflow_backend.ratelimit.LoginLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Session", description = "How the web logs in. A program should use a personal token")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthenticationManager authenticationManager;
  private final JwtService jwtService;
  private final LoginLimiter loginLimiter;

  public AuthController(
      AuthenticationManager authenticationManager,
      JwtService jwtService,
      LoginLimiter loginLimiter) {
    this.authenticationManager = authenticationManager;
    this.jwtService = jwtService;
    this.loginLimiter = loginLimiter;
  }

  @Operation(summary = "Log in with username and password")
  @SecurityRequirements
  @PostMapping("/login")
  public LoginResponse login(
      @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
    String attempt = loginLimiter.attempt(httpRequest, request.username());
    authenticationManager.authenticate(
        new UsernamePasswordAuthenticationToken(request.username(), request.password()));
    loginLimiter.succeeded(attempt);
    return new LoginResponse(jwtService.generateToken(request.username()));
  }
}
