package com.amuryllis.teamflow_backend.account;

import com.amuryllis.teamflow_backend.mail.MailSettings;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The codes of 6 digits. The database only has an HMAC of each one: with a plain hash, whoever
 * reads it would find the code by trying the million that exist.
 */
@Component
class EmailCodes {

  static final Duration LIFE = Duration.ofMinutes(10);
  static final int MAX_ATTEMPTS = 5;

  enum Purpose {
    CONFIRM_EMAIL,
    RESET_PASSWORD
  }

  /** A code that is right, and whose it is. Empty when its email has no account. */
  record Match(long id, Optional<Long> userId, int sessionVersion) {}

  private record Row(long id, byte[] codeHmac, Long userId, int sessionVersion) {}

  private static final String ALGORITHM = "HmacSHA256";
  private static final byte[] NO_CODE = new byte[32];

  private final JdbcClient jdbc;
  private final SecretKeySpec key;
  private final SecureRandom random = new SecureRandom();

  EmailCodes(JdbcClient jdbc, MailSettings settings) {
    this.jdbc = jdbc;
    this.key =
        settings.isReady()
            ? new SecretKeySpec(settings.codeKey().getBytes(StandardCharsets.UTF_8), ALGORITHM)
            : null;
  }

  /** The one from before stops working. Without a user, it is one that nobody receives. */
  String create(Purpose purpose, String email, Long userId, int sessionVersion) {
    String code = "%06d".formatted(random.nextInt(1_000_000));
    OffsetDateTime now = OffsetDateTime.now();
    jdbc.sql("DELETE FROM email_codes WHERE expires_at < :now").param("now", now).update();
    jdbc.sql(
            """
            INSERT INTO email_codes
              (purpose, subject, code_hmac, user_id, session_version, expires_at)
            VALUES (:purpose, :subject, :hmac, :user, :version, :expires)
            ON CONFLICT (purpose, subject) DO UPDATE SET
              code_hmac = excluded.code_hmac, user_id = excluded.user_id,
              session_version = excluded.session_version, expires_at = excluded.expires_at,
              attempts = 0
            """)
        .param("purpose", purpose.name())
        .param("subject", subject(purpose, email, userId))
        .param("hmac", hmac(purpose, email, code))
        .param("user", userId, java.sql.Types.BIGINT)
        .param("version", sessionVersion)
        .param("expires", now.plus(LIFE))
        .update();
    return code;
  }

  /**
   * Counts the attempt, right or wrong, and does the same work whether there is a code or not. Call
   * it outside a transaction: undoing one would give the attempt back.
   *
   * @param userId only to confirm an email, where it is known
   */
  Optional<Match> check(Purpose purpose, String email, Long userId, String code) {
    Optional<Row> row =
        jdbc.sql(
                """
                UPDATE email_codes SET attempts = attempts + 1
                WHERE purpose = :purpose AND subject = :subject
                  AND attempts < :most AND expires_at > :now
                RETURNING id, code_hmac, user_id, session_version
                """)
            .param("purpose", purpose.name())
            .param("subject", subject(purpose, email, userId))
            .param("most", MAX_ATTEMPTS)
            .param("now", OffsetDateTime.now())
            .query(
                (found, n) ->
                    new Row(
                        found.getLong("id"),
                        found.getBytes("code_hmac"),
                        found.getObject("user_id", Long.class),
                        found.getInt("session_version")))
            .optional();
    boolean isRight =
        MessageDigest.isEqual(
            row.map(Row::codeHmac).orElse(NO_CODE), hmac(purpose, email, code));
    return row.filter(found -> isRight)
        .map(found -> new Match(found.id(), Optional.ofNullable(found.userId()), found.sessionVersion()));
  }

  /** False when it was used a moment before: two requests at once cannot both have it. */
  boolean use(Match match) {
    return jdbc.sql("DELETE FROM email_codes WHERE id = :id").param("id", match.id()).update() == 1;
  }

  private String subject(Purpose purpose, String email, Long userId) {
    return purpose == Purpose.CONFIRM_EMAIL
        ? "user:" + userId
        : HexFormat.of().formatHex(hmac("subject", email));
  }

  /** Also of the purpose and the email: a code is worth nothing for anything else. */
  private byte[] hmac(Purpose purpose, String email, String code) {
    return hmac(purpose.name(), email, code);
  }

  private byte[] hmac(String... parts) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(key);
      // None of them can have a line break.
      return mac.doFinal(String.join("\n", parts).getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException | InvalidKeyException e) {
      throw new IllegalStateException(e);
    }
  }
}
