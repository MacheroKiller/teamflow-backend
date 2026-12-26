package com.amuryllis.teamflow_backend.account;

import com.amuryllis.teamflow_backend.account.EmailCodes.Match;
import com.amuryllis.teamflow_backend.account.EmailCodes.Purpose;
import com.amuryllis.teamflow_backend.account.dto.RecoveryPasswordRequest;
import com.amuryllis.teamflow_backend.auth.dto.LoginResponse;
import com.amuryllis.teamflow_backend.mail.Mail;
import com.amuryllis.teamflow_backend.mail.MailSettings;
import com.amuryllis.teamflow_backend.mail.Mailer;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * For who forgot their password. Nothing here tells whether an email has an account: not the
 * answer, not its status and not how long it takes.
 */
@Service
public class RecoveryService {

  private final AppUserRepository userRepository;
  private final AccountService accountService;
  private final EmailCodes codes;
  private final Mailer mailer;
  private final MailSettings settings;
  private final TransactionTemplate transaction;

  RecoveryService(
      AppUserRepository userRepository,
      AccountService accountService,
      EmailCodes codes,
      Mailer mailer,
      MailSettings settings,
      TransactionTemplate transaction) {
    this.userRepository = userRepository;
    this.accountService = accountService;
    this.codes = codes;
    this.mailer = mailer;
    this.settings = settings;
    this.transaction = transaction;
  }

  public boolean isOffered() {
    return settings.isReady();
  }

  public void requireOffered() {
    if (!isOffered()) {
      throw new EmailOffException();
    }
  }

  /** The request ends before anybody looks for the account. */
  public void ask(String writtenEmail) {
    String email = EmailService.clean(writtenEmail);
    mailer.later(
        () -> {
          AppUser user = userRepository.findByEmail(email).orElse(null);
          String code =
              codes.create(
                  Purpose.RESET_PASSWORD,
                  email,
                  user == null ? null : user.getId(),
                  user == null ? 0 : user.getSessionVersion());
          if (user != null) {
            mailer.send(email, Mail.recovery(user.getUsername(), code));
          }
        });
  }

  /** Not a transaction as a whole: a wrong attempt has to count. */
  public LoginResponse changePassword(RecoveryPasswordRequest request) {
    // Before the code: it is the same for everybody, and does not use up an attempt.
    accountService.checkNewPassword(request.newPassword());
    String email = EmailService.clean(request.email());
    Match match =
        codes
            .check(Purpose.RESET_PASSWORD, email, null, request.code())
            .orElseThrow(InvalidCodeException::new);
    return transaction.execute(
        status -> {
          AppUser user =
              match
                  .userId()
                  .flatMap(userRepository::findById)
                  // The password or the email could have changed since the code was sent.
                  .filter(found -> found.getSessionVersion() == match.sessionVersion())
                  .filter(found -> email.equals(found.getEmail()))
                  .orElseThrow(InvalidCodeException::new);
          if (!codes.use(match)) {
            throw new InvalidCodeException();
          }
          return accountService.setPassword(
              user, request.newPassword(), Boolean.TRUE.equals(request.revokeTokens()));
        });
  }
}
