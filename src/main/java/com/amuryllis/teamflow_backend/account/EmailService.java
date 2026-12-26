package com.amuryllis.teamflow_backend.account;

import com.amuryllis.teamflow_backend.account.EmailCodes.Match;
import com.amuryllis.teamflow_backend.account.EmailCodes.Purpose;
import com.amuryllis.teamflow_backend.account.dto.EmailRequest;
import com.amuryllis.teamflow_backend.account.dto.EmailResponse;
import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.error.InvalidRequestException;
import com.amuryllis.teamflow_backend.error.NotFoundException;
import com.amuryllis.teamflow_backend.mail.Mail;
import com.amuryllis.teamflow_backend.mail.MailSettings;
import com.amuryllis.teamflow_backend.mail.Mailer;
import com.amuryllis.teamflow_backend.ratelimit.CodeLimiter;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import java.util.Locale;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The email of an account. It is private: only its owner reads it, from the web, and never through
 * a token. An email that belongs to another account gets the same answers as a free one.
 */
@Service
public class EmailService {

  private final AppUserRepository userRepository;
  private final EmailCodes codes;
  private final Mailer mailer;
  private final MailSettings settings;
  private final CodeLimiter limiter;
  private final PasswordEncoder passwordEncoder;
  private final CurrentUser currentUser;
  private final ApplicationEventPublisher events;
  private final TransactionTemplate transaction;

  EmailService(
      AppUserRepository userRepository,
      EmailCodes codes,
      Mailer mailer,
      MailSettings settings,
      CodeLimiter limiter,
      PasswordEncoder passwordEncoder,
      CurrentUser currentUser,
      ApplicationEventPublisher events,
      TransactionTemplate transaction) {
    this.userRepository = userRepository;
    this.codes = codes;
    this.mailer = mailer;
    this.settings = settings;
    this.limiter = limiter;
    this.passwordEncoder = passwordEncoder;
    this.currentUser = currentUser;
    this.events = events;
    this.transaction = transaction;
  }

  /** How every email is kept and compared. */
  static String clean(String email) {
    return email.toLowerCase(Locale.ROOT);
  }

  @Transactional(readOnly = true)
  public EmailResponse get() {
    return answer(user());
  }

  @Transactional(readOnly = true)
  public void checkChange(EmailRequest request) {
    requireEmail();
    AppUser user = user();
    if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
      throw new InvalidRequestException("currentPassword", "is not correct");
    }
    if (clean(request.email()).equals(user.getEmail())) {
      throw new InvalidRequestException("email", "is already the one of this account");
    }
  }

  /** After `checkChange`. The one from before keeps working until the new one is confirmed. */
  @Transactional
  public EmailResponse change(String email) {
    AppUser user = user();
    user.askForEmail(clean(email));
    events.publishEvent(new EmailAsked(user.getId()));
    return answer(user);
  }

  @Transactional
  public void sendAgain() {
    requireEmail();
    AppUser user = user();
    if (user.getPendingEmail() == null) {
      throw new InvalidRequestException("email", "is already confirmed, or was never written");
    }
    events.publishEvent(new EmailAsked(user.getId()));
  }

  /** Not a transaction as a whole: a wrong attempt has to count. */
  public EmailResponse confirm(String code) {
    requireEmail();
    AppUser asking = user();
    String email = asking.getPendingEmail() == null ? "" : asking.getPendingEmail();
    Match match =
        codes
            .check(Purpose.CONFIRM_EMAIL, email, asking.getId(), code)
            .orElseThrow(InvalidCodeException::new);
    return transaction.execute(
        status -> {
          // Two accounts with the same email wait for each other here. The unique index would stop
          // the second one too, but PostgreSQL writes the email in its error.
          userRepository.lockEmail(email);
          AppUser user = user();
          if (!codes.use(match)
              || !email.equals(user.getPendingEmail())
              || userRepository.existsByEmail(email)) {
            throw new InvalidCodeException();
          }
          String previous = user.confirmEmail();
          if (previous != null) {
            events.publishEvent(new EmailChanged(user.getUsername(), previous));
          }
          return answer(user);
        });
  }

  /** Once the account is saved, and apart from the request that asked for it. */
  @TransactionalEventListener
  void onEmailAsked(EmailAsked asked) {
    mailer.later(() -> userRepository.findById(asked.userId()).ifPresent(this::sendCode));
  }

  @TransactionalEventListener
  void onEmailChanged(EmailChanged changed) {
    mailer.later(() -> mailer.send(changed.previous(), Mail.emailChanged(changed.username())));
  }

  private void sendCode(AppUser user) {
    String email = user.getPendingEmail();
    if (email == null || !limiter.canReceive(email)) {
      return;
    }
    // Also when it has an owner: without a code, trying one would answer faster.
    String code =
        codes.create(Purpose.CONFIRM_EMAIL, email, user.getId(), user.getSessionVersion());
    Optional<AppUser> owner = userRepository.findByEmail(email);
    mailer.send(
        email,
        owner
            .map(account -> Mail.alreadyYours(account.getUsername()))
            .orElseGet(() -> Mail.confirmation(code)));
  }

  private EmailResponse answer(AppUser user) {
    return new EmailResponse(user.getEmail(), user.getPendingEmail(), settings.isReady());
  }

  private void requireEmail() {
    if (!settings.isReady()) {
      throw new EmailOffException();
    }
  }

  private AppUser user() {
    currentUser.requirePerson();
    return userRepository
        .findByUsername(currentUser.username())
        .orElseThrow(() -> new NotFoundException("User", currentUser.username()));
  }
}
