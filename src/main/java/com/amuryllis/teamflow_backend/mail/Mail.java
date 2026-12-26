package com.amuryllis.teamflow_backend.mail;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Every email that TeamFlow sends. None has the name that a person chose for themselves: whoever
 * signs up with the email of somebody else would write in it whatever they wanted.
 *
 * @param code null when it has none
 * @param button null when it has none
 */
public record Mail(
    MailKind kind,
    String subject,
    String title,
    List<String> before,
    String code,
    List<String> after,
    Button button) {

  record Button(String text, String path) {}

  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("d MMMM yyyy 'at' HH:mm 'UTC'", Locale.ENGLISH);
  private static final String LIFE = "It works once, for 10 minutes. Do not share it with anybody.";
  private static final Button RECOVER = new Button("Change my password", "/forgot-password");

  public static Mail confirmation(String code) {
    return new Mail(
        MailKind.CONFIRMATION,
        "Confirm your email for TeamFlow",
        "Confirm your email",
        List.of("Write this code in TeamFlow to confirm that this email is yours:"),
        code,
        List.of(
            LIFE, "If you did not ask for it, ignore this email: without the code nothing happens."),
        null);
  }

  /** To the owner of the email, instead of a code, when somebody else tries to use it. */
  public static Mail alreadyYours(String username) {
    return new Mail(
        MailKind.CONFIRMATION,
        "You already have a TeamFlow account",
        "You already have an account",
        List.of(
            "Somebody tried to use this email in another TeamFlow account. It already belongs to"
                + " yours, %s, and nothing changed.".formatted(username),
            "If it was you, log in as %s. If you forgot your password, you can change it."
                .formatted(username)),
        null,
        List.of("If it was not you, there is nothing to do."),
        RECOVER);
  }

  public static Mail recovery(String username, String code) {
    return new Mail(
        MailKind.RECOVERY,
        "Your code to change your TeamFlow password",
        "Change your password",
        List.of("Write this code in TeamFlow to choose a new password for %s:".formatted(username)),
        code,
        List.of(
            LIFE, "If you did not ask for it, ignore this email: your password has not changed."),
        null);
  }

  public static Mail passwordChanged(String username, boolean tokensRevoked) {
    return new Mail(
        MailKind.WARNING,
        "Your TeamFlow password changed",
        "Your password changed",
        List.of(
            "The password of %s changed on %s. Every other session was closed."
                .formatted(username, now()),
            tokensRevoked
                ? "All your API tokens were revoked too."
                : "Your API tokens keep working. You can revoke them in TeamFlow."),
        null,
        List.of("If it was not you, change it again right now."),
        RECOVER);
  }

  /** To the previous one, which does not learn which one is new. */
  public static Mail emailChanged(String username) {
    return new Mail(
        MailKind.WARNING,
        "The email of your TeamFlow account changed",
        "Your account has another email",
        List.of(
            "The account %s changed its email on %s. This one no longer recovers its password."
                .formatted(username, now())),
        null,
        List.of(
            "If it was not you, somebody knows your password. Log in and change it, which closes"
                + " their session, and then write your email again."),
        new Button("Log in", "/login"));
  }

  private static String now() {
    return OffsetDateTime.now(ZoneOffset.UTC).format(WHEN);
  }
}
