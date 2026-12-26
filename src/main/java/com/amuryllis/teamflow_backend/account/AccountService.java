package com.amuryllis.teamflow_backend.account;

import com.amuryllis.teamflow_backend.account.dto.PasswordRequest;
import com.amuryllis.teamflow_backend.account.dto.SignUpRequest;
import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.auth.JwtService;
import com.amuryllis.teamflow_backend.auth.dto.LoginResponse;
import com.amuryllis.teamflow_backend.change.Author;
import com.amuryllis.teamflow_backend.change.ChangeLog;
import com.amuryllis.teamflow_backend.change.enums.ChangeType;
import com.amuryllis.teamflow_backend.error.ConflictException;
import com.amuryllis.teamflow_backend.error.InvalidRequestException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.mail.Mail;
import com.amuryllis.teamflow_backend.mail.MailSettings;
import com.amuryllis.teamflow_backend.mail.Mailer;
import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.ratelimit.CodeLimiter;
import com.amuryllis.teamflow_backend.token.TokenService;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import com.amuryllis.teamflow_backend.workspace.Workspace;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMember;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import com.amuryllis.teamflow_backend.workspace.WorkspaceRepository;
import com.amuryllis.teamflow_backend.workspace.enums.WorkspaceRole;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/** The accounts that people create on their own, and their sessions. */
@Service
public class AccountService {

  private static final String FIRST_PROJECT = "My first project";

  private final AppUserRepository userRepository;
  private final WorkspaceRepository workspaceRepository;
  private final WorkspaceMemberRepository memberRepository;
  private final ProjectRepository projectRepository;
  private final TokenService tokenService;
  private final PasswordRules passwordRules;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final ChangeLog changeLog;
  private final CurrentUser currentUser;
  private final Mailer mailer;
  private final MailSettings mailSettings;
  private final CodeLimiter codeLimiter;
  private final ApplicationEventPublisher events;

  AccountService(
      AppUserRepository userRepository,
      WorkspaceRepository workspaceRepository,
      WorkspaceMemberRepository memberRepository,
      ProjectRepository projectRepository,
      TokenService tokenService,
      PasswordRules passwordRules,
      PasswordEncoder passwordEncoder,
      JwtService jwtService,
      ChangeLog changeLog,
      CurrentUser currentUser,
      Mailer mailer,
      MailSettings mailSettings,
      CodeLimiter codeLimiter,
      ApplicationEventPublisher events) {
    this.userRepository = userRepository;
    this.workspaceRepository = workspaceRepository;
    this.memberRepository = memberRepository;
    this.projectRepository = projectRepository;
    this.tokenService = tokenService;
    this.passwordRules = passwordRules;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.changeLog = changeLog;
    this.currentUser = currentUser;
    this.mailer = mailer;
    this.mailSettings = mailSettings;
    this.codeLimiter = codeLimiter;
    this.events = events;
  }

  /** For whoever has just proved who they are. */
  @Transactional(readOnly = true)
  public LoginResponse openSession(String username) {
    return openSession(get(username));
  }

  /** With a workspace of its own and an empty project, to start at once. */
  @Transactional
  public LoginResponse signUp(SignUpRequest request) {
    check("password", request.password());
    if (userRepository.findInAnyCase(request.username()).isPresent()) {
      throw new ConflictException("The username %s is taken".formatted(request.username()));
    }
    String name = request.displayName().strip();
    // Two at the same time: the database lets only one in, and the other gets a 409 too.
    AppUser user =
        userRepository.saveAndFlush(
            new AppUser(request.username(), name, passwordEncoder.encode(request.password())));
    Workspace workspace = workspaceRepository.save(new Workspace(name + "'s workspace"));
    memberRepository.save(new WorkspaceMember(workspace, user, WorkspaceRole.OWNER));
    Project project = projectRepository.save(new Project(workspace, FIRST_PROJECT));
    changeLog.record(
        new Author(user, null, null),
        project.getId(),
        project.getName(),
        ChangeType.PROJECT_CREATED,
        List.of());
    if (request.email() != null && mailSettings.isReady()) {
      user.askForEmail(EmailService.clean(request.email()));
      codeLimiter.countFirst(user.getUsername());
      events.publishEvent(new EmailAsked(user.getId()));
    }
    return openSession(user);
  }

  /** Closes the other sessions: the answer has the new one of whoever asks. */
  @Transactional
  public LoginResponse changePassword(PasswordRequest request) {
    AppUser user = get(currentUser.username());
    if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
      throw new InvalidRequestException("currentPassword", "is not correct");
    }
    checkNewPassword(request.newPassword());
    return setPassword(user, request.newPassword(), Boolean.TRUE.equals(request.revokeTokens()));
  }

  /** For whoever has already proved that the account is theirs. */
  LoginResponse setPassword(AppUser user, String newPassword, boolean revokeTokens) {
    user.changePassword(passwordEncoder.encode(newPassword));
    if (revokeTokens) {
      tokenService.revokeAll(user.getUsername());
    }
    events.publishEvent(new SessionsClosed(user.getUsername()));
    events.publishEvent(new PasswordChanged(user.getId(), revokeTokens));
    return openSession(user);
  }

  @TransactionalEventListener
  void onPasswordChanged(PasswordChanged changed) {
    mailer.later(
        () ->
            userRepository
                .findById(changed.userId())
                .filter(user -> user.getEmail() != null)
                .ifPresent(
                    user ->
                        mailer.send(
                            user.getEmail(),
                            Mail.passwordChanged(user.getUsername(), changed.tokensRevoked()))));
  }

  void checkNewPassword(String password) {
    check("newPassword", password);
  }

  private LoginResponse openSession(AppUser user) {
    return new LoginResponse(
        jwtService.generateToken(user.getUsername(), user.getSessionVersion()));
  }

  private void check(String field, String password) {
    passwordRules
        .problemOf(password)
        .ifPresent(
            problem -> {
              throw new InvalidRequestException(field, problem);
            });
  }

  private AppUser get(String username) {
    return userRepository
        .findByUsername(username)
        .orElseThrow(() -> new NotFoundException("User", username));
  }
}
