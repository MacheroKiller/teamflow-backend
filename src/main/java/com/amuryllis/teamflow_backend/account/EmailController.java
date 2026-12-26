package com.amuryllis.teamflow_backend.account;

import com.amuryllis.teamflow_backend.account.dto.CodeRequest;
import com.amuryllis.teamflow_backend.account.dto.EmailRequest;
import com.amuryllis.teamflow_backend.account.dto.EmailResponse;
import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.ratelimit.CodeLimiter;
import com.amuryllis.teamflow_backend.ratelimit.LoginLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Session")
@RestController
@RequestMapping("/api/v1/me/email")
class EmailController {

  private final EmailService emailService;
  private final CurrentUser currentUser;
  private final CodeLimiter codeLimiter;
  private final LoginLimiter loginLimiter;

  EmailController(
      EmailService emailService,
      CurrentUser currentUser,
      CodeLimiter codeLimiter,
      LoginLimiter loginLimiter) {
    this.emailService = emailService;
    this.currentUser = currentUser;
    this.codeLimiter = codeLimiter;
    this.loginLimiter = loginLimiter;
  }

  @Operation(summary = "Get your email", description = "Only from the web: no token reads it.")
  @GetMapping
  EmailResponse get() {
    return emailService.get();
  }

  @Operation(
      summary = "Add or change your email",
      description =
          """
          Only from the web. It sends a code to the new email, and the one from before works until
          that code comes back.""")
  @PutMapping
  EmailResponse change(@Valid @RequestBody EmailRequest request, HttpServletRequest httpRequest) {
    currentUser.requirePerson();
    // First what can be wrong: it does not use up a code.
    String attempt = loginLimiter.attempt(currentUser.username());
    emailService.checkChange(request);
    loginLimiter.succeeded(attempt);
    codeLimiter.askAs(httpRequest, currentUser.username());
    return emailService.change(request.email());
  }

  @Operation(summary = "Send the code again", description = "The one from before stops working.")
  @PostMapping("/code")
  @ResponseStatus(HttpStatus.ACCEPTED)
  void sendAgain(HttpServletRequest httpRequest) {
    currentUser.requirePerson();
    codeLimiter.askAs(httpRequest, currentUser.username());
    emailService.sendAgain();
  }

  @Operation(summary = "Confirm your email with its code")
  @PostMapping("/confirm")
  EmailResponse confirm(@Valid @RequestBody CodeRequest request, HttpServletRequest httpRequest) {
    currentUser.requirePerson();
    codeLimiter.check(httpRequest);
    return emailService.confirm(request.code());
  }
}
